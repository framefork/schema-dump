package org.framefork.schema.dump.internal.postgres;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.CatalogOption;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DependencyLoadMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.Index;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.MissingSchemas;
import org.jspecify.annotations.Nullable;

/**
 * Loads a live PostgreSQL 17 or 18 schema into a {@link SchemaModel}, from {@code pg_catalog} and the {@code pg_get_*} functions: the schemas, the enums,
 * composite types, range types and domains, the sequences that no identity column owns, the tables with their constraints, indexes and comments, the
 * functions, procedures and aggregates, the views and materialized views, the extensions, the triggers and rules of the selected tables and views, and the
 * foreign servers and foreign-data wrappers that their foreign tables use. It never reads user mappings.
 *
 * <p>Expressions, such as defaults and checks, are the text PostgreSQL prints for them. That text names the objects of the connection's {@code search_path}
 * without their schema, so the loader never changes the {@code search_path}.
 *
 * <p>Besides the objects the options select, it loads as dependencies the tables, views and composite types whose rows a selected function returns, and the
 * domains that a loaded column or domain is of, unless {@link LoadOptions#dependencies()} is {@link DependencyLoadMode#IGNORE}. It leaves out what
 * extensions own, unless {@link LoadOptions#extensionObjects()} says otherwise. It skips the queries of the kinds that {@link LoadOptions#kinds()} leaves
 * out, except the domains, whose names the references of the loaded columns need.
 *
 * <p>Any role that can connect can load, and the catalog shows it every definition, so {@link LoadOptions#unreadableDefinitions()} changes nothing. It
 * uses {@code java.sql} only; the caller brings the JDBC driver.
 *
 * <p>Internal: {@link org.framefork.schema.dump.SchemaLoader} is the API.
 */
public final class PostgresLoader
{

    private static final String SCHEMAS = """
        SELECT nspname, quote_ident(nspname) AS quoted, obj_description(oid, 'pg_namespace') AS comment
        FROM pg_namespace
        WHERE nspname = ANY (?)
        """;

    /** Without the sequences of identity columns, whose sequence depends on the column. The type of the values is {@code t}. */
    private static final String SEQUENCES = """
        SELECT c.oid, n.nspname AS object_schema, c.relname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name,
            obj_description(c.oid, 'pg_class') AS comment, s.seqstart, s.seqincrement, s.seqmin, s.seqmax, s.seqcycle, s.seqcache,
            format_type(s.seqtypid, NULL) AS formatted_type, CASE WHEN e.oid <> t.oid THEN 1 ELSE 0 END AS dimensions,
            o.owner_schema, o.owner_name, o.owner_quoted_schema, o.owner_quoted_name, o.owner_column, o.owner_column_quoted,
            %s
        FROM pg_sequence s
        JOIN pg_class c ON c.oid = s.seqrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        JOIN pg_type t ON t.oid = s.seqtypid
        JOIN pg_namespace tn ON tn.oid = t.typnamespace
        JOIN %s
        JOIN pg_namespace en ON en.oid = e.typnamespace
        LEFT JOIN LATERAL (
            SELECT on_.nspname AS owner_schema, oc.relname AS owner_name, quote_ident(on_.nspname) AS owner_quoted_schema, quote_ident(oc.relname) AS owner_quoted_name,
                oa.attname AS owner_column, quote_ident(oa.attname) AS owner_column_quoted
            FROM pg_depend d
            JOIN pg_class oc ON oc.oid = d.refobjid
            JOIN pg_namespace on_ ON on_.oid = oc.relnamespace
            JOIN pg_attribute oa ON oa.attrelid = d.refobjid AND oa.attnum = d.refobjsubid
            WHERE d.classid = 'pg_class'::regclass AND d.objid = c.oid AND d.refclassid = 'pg_class'::regclass AND d.deptype = 'a' AND d.refobjsubid > 0
            LIMIT 1
        ) o ON true
        WHERE n.nspname = ANY (?)
            AND NOT EXISTS (SELECT FROM pg_depend d WHERE d.classid = 'pg_class'::regclass AND d.objid = c.oid AND d.deptype = 'i')
        """.formatted(PostgresRows.TYPE_COLUMNS, PostgresRows.ELEMENT_TYPE);

    private static final String SELECT_RELATIONS = """
        SELECT c.oid, n.nspname AS object_schema, c.relname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name,
            obj_description(c.oid, 'pg_class') AS comment, c.relkind, c.relpersistence, c.relispartition, pg_get_expr(c.relpartbound, c.oid) AS partition_bound,
            CASE WHEN c.relkind = 'p' THEN pg_get_partkeydef(c.oid) END AS partition_key,
            fs.srvname AS server, quote_ident(fs.srvname) AS server_quoted, c.reloptions, ft.ftoptions,
            otn.nspname AS of_type_schema, ot.typname AS of_type_name, quote_ident(otn.nspname) AS of_type_quoted_schema, quote_ident(ot.typname) AS of_type_quoted_name
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        LEFT JOIN pg_foreign_table ft ON ft.ftrelid = c.oid
        LEFT JOIN pg_foreign_server fs ON fs.oid = ft.ftserver
        LEFT JOIN pg_type ot ON ot.oid = c.reloftype
        LEFT JOIN pg_namespace otn ON otn.oid = ot.typnamespace
        """;

    /** Ordinary, partitioned and foreign tables, views and materialized views. */
    private static final String RELATIONS = SELECT_RELATIONS + "WHERE n.nspname = ANY (?) AND c.relkind IN ('r', 'p', 'f', 'v', 'm')";

    private static final String RELATIONS_BY_OID = SELECT_RELATIONS + "WHERE c.oid = ANY (?) AND c.relkind IN ('r', 'p', 'f', 'v')";

    private static final String SELECTS = """
        SELECT oid, pg_get_viewdef(oid) AS definition
        FROM pg_class
        WHERE oid = ANY (?)
        """;

    /** The type is {@code t}. */
    private static final String COLUMNS = """
        SELECT a.attrelid, a.attname, quote_ident(a.attname) AS attname_quoted, col_description(a.attrelid, a.attnum) AS comment,
            format_type(a.atttypid, a.atttypmod) AS formatted_type, CASE WHEN e.oid <> t.oid THEN greatest(1, a.attndims) ELSE 0 END AS dimensions,
            CASE WHEN a.attcollation <> t.typcollation THEN quote_ident(cn.nspname) || '.' || quote_ident(co.collname) END AS collation,
            a.attnotnull, a.attidentity, a.attgenerated, pg_get_expr(d.adbin, d.adrelid) AS expression, a.attislocal,
            i.identity_schema, i.identity_name, i.identity_quoted_schema, i.identity_quoted_name, i.seqstart, i.seqincrement, i.seqmin, i.seqmax, i.seqcache, i.seqcycle,
            i.identity_type, i.identity_type_name,
            nn.conname AS not_null, quote_ident(nn.conname) AS not_null_quoted, nn.connoinherit AS not_null_no_inherit, nn.convalidated AS not_null_validated,
            nn.conislocal AS not_null_local,
            %s
        FROM pg_attribute a
        JOIN pg_type t ON t.oid = a.atttypid
        JOIN pg_namespace tn ON tn.oid = t.typnamespace
        JOIN %s
        JOIN pg_namespace en ON en.oid = e.typnamespace
        LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
        LEFT JOIN pg_collation co ON co.oid = a.attcollation
        LEFT JOIN pg_namespace cn ON cn.oid = co.collnamespace
        LEFT JOIN LATERAL (
            SELECT sn.nspname AS identity_schema, sc.relname AS identity_name, quote_ident(sn.nspname) AS identity_quoted_schema, quote_ident(sc.relname) AS identity_quoted_name,
                q.seqstart, q.seqincrement, q.seqmin, q.seqmax, q.seqcache, q.seqcycle, format_type(q.seqtypid, NULL) AS identity_type, it.typname AS identity_type_name
            FROM pg_depend x
            JOIN pg_class sc ON sc.oid = x.objid AND sc.relkind = 'S'
            JOIN pg_namespace sn ON sn.oid = sc.relnamespace
            JOIN pg_sequence q ON q.seqrelid = sc.oid
            JOIN pg_type it ON it.oid = q.seqtypid
            WHERE a.attidentity <> '' AND x.classid = 'pg_class'::regclass AND x.refclassid = 'pg_class'::regclass AND x.refobjid = a.attrelid AND x.refobjsubid = a.attnum
                AND x.deptype = 'i'
            LIMIT 1
        ) i ON true
        LEFT JOIN pg_constraint nn ON nn.conrelid = a.attrelid AND nn.contype = 'n' AND nn.conkey[1] = a.attnum
        WHERE a.attrelid = ANY (?) AND a.attnum > 0 AND NOT a.attisdropped
        ORDER BY a.attrelid, a.attnum
        """.formatted(PostgresRows.TYPE_COLUMNS, PostgresRows.ELEMENT_TYPE);

    /**
     * Primary keys, unique constraints, exclusion constraints, foreign keys and checks. PostgreSQL makes a foreign key into a partitioned table out of
     * several: the declared one and one per partition, which are children of the declared one on the same table.
     */
    private static final String CONSTRAINTS = """
        SELECT c.conrelid, c.contype, c.conname, quote_ident(c.conname) AS conname_quoted, pg_get_constraintdef(c.oid) AS definition,
            c.confrelid::regclass::text AS referenced,
            fn.nspname AS referenced_schema, f.relname AS referenced_name, quote_ident(fn.nspname) AS referenced_quoted_schema, quote_ident(f.relname) AS referenced_quoted_name,
            i.relname AS used_index, quote_ident(i.relname) AS used_index_quoted,
            EXISTS (SELECT FROM pg_constraint p WHERE p.oid = c.conparentid AND p.conrelid = c.conrelid) AS made_by_postgres,
            EXISTS (SELECT FROM pg_constraint p WHERE p.oid = c.conparentid AND p.conrelid <> c.conrelid) AS from_parent_table, c.conislocal, c.convalidated,
            (
                SELECT count(*)
                FROM pg_index u
                WHERE u.indrelid = c.confrelid AND u.indisunique AND u.indpred IS NULL AND u.indexprs IS NULL
                    AND (SELECT array_agg(k ORDER BY k) FROM unnest((u.indkey::int2[])[0:u.indnkeyatts - 1]) k) = (SELECT array_agg(k ORDER BY k) FROM unnest(c.confkey) k)
            ) AS usable_indexes
        FROM pg_constraint c
        LEFT JOIN pg_class f ON f.oid = c.confrelid
        LEFT JOIN pg_namespace fn ON fn.oid = f.relnamespace
        LEFT JOIN pg_class i ON i.oid = c.conindid
        WHERE c.conrelid = ANY (?) AND c.contype IN ('p', 'u', 'x', 'f', 'c')
        ORDER BY c.conrelid, array_position(ARRAY['p', 'u', 'x', 'f', 'c'], c.contype::text), c.conname
        """;

    /** Without the ones that belong to a constraint. */
    private static final String INDEXES = """
        SELECT i.indrelid, c.relname, quote_ident(c.relname) AS relname_quoted, pg_get_indexdef(i.indexrelid) AS definition, p.relname AS parent,
            quote_ident(p.relname) AS parent_quoted
        FROM pg_index i
        JOIN pg_class c ON c.oid = i.indexrelid
        LEFT JOIN pg_inherits h ON h.inhrelid = i.indexrelid
        LEFT JOIN pg_class p ON p.oid = h.inhparent
        WHERE i.indrelid = ANY (?)
            AND NOT EXISTS (SELECT FROM pg_constraint k WHERE k.conindid = i.indexrelid AND k.conrelid = i.indrelid AND k.contype IN ('p', 'u', 'x'))
        ORDER BY i.indrelid, c.relname
        """;

    private static final String PARENTS = """
        SELECT i.inhrelid, n.nspname AS parent_schema, c.relname AS parent_name, quote_ident(n.nspname) AS parent_quoted_schema, quote_ident(c.relname) AS parent_quoted_name
        FROM pg_inherits i
        JOIN pg_class c ON c.oid = i.inhparent
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE i.inhrelid = ANY (?)
        ORDER BY i.inhrelid, i.inhseqno
        """;

    private static final String DEFAULTS = """
        SELECT n.nspname AS object_schema, c.relname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name,
            a.attname, pg_get_expr(d.adbin, d.adrelid) AS expression
        FROM pg_attrdef d
        JOIN pg_attribute a ON a.attrelid = d.adrelid AND a.attnum = d.adnum
        JOIN pg_class c ON c.oid = d.adrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = ANY (?)
        """;

    private static final String SEARCH_PATH = "SELECT current_setting('search_path')";

    private PostgresLoader()
    {
    }

    /**
     * @throws SQLException when the options name no schema and the connection has no current one, or name a schema that {@code pg_namespace} does not
     *     have; a schema that is there but whose objects the user may not see loads as it is
     */
    public static SchemaModel load(Connection connection, LoadOptions options) throws SQLException
    {
        List<String> schemas = options.schemas().isEmpty() ? defaultSchemas(connection) : options.schemas();
        PostgresCatalog catalog = new PostgresCatalog(connection);
        if (!options.schemas().isEmpty()) {
            MissingSchemas.failOnMissing(schemas, Set.copyOf(catalog.inSchemas("SELECT nspname FROM pg_namespace WHERE nspname = ANY (?)", schemas, row -> row.getString(1))));
        }
        PostgresExtensionObjects leftOut = PostgresExtensionObjects.leftOut(catalog, options.extensionObjects());

        Set<ObjectKind> kinds = options.kinds();
        boolean withRelations = Stream.of(ObjectKind.TABLE, ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW, ObjectKind.TRIGGER, ObjectKind.RULE, ObjectKind.FOREIGN_SERVER,
            ObjectKind.FOREIGN_DATA_WRAPPER).anyMatch(kinds::contains);
        // The tables and views that the patterns select, whose triggers, rules and foreign servers the kinds may select without them.
        List<Relation> selectedRelations = !withRelations ? List.of() : catalog.inSchemas(RELATIONS, schemas, row -> relation(row, false)).stream()
            .filter(relation -> options.selects(relation.name().schema(), relation.name().name()) && !leftOut.relations().contains(relation.oid()))
            .toList();
        List<Relation> relations = new ArrayList<>(selectedRelations.stream().filter(relation -> kinds.contains(relation.objectKind())).toList());
        List<PostgresTypeLoader.TypeRow> types = new ArrayList<>(kinds.contains(ObjectKind.TYPE) ? PostgresTypeLoader.types(catalog, schemas, options, leftOut) : List.of());
        List<PostgresRoutineLoader.RoutineRow> routines = kinds.contains(ObjectKind.FUNCTION) || kinds.contains(ObjectKind.PROCEDURE)
            ? PostgresRoutineLoader.routines(catalog, schemas, options, leftOut)
            : List.of();
        // The rows that a selected function returns, also of what the options do not select.
        Set<Long> rowRelations = routines.stream().map(PostgresRoutineLoader.RoutineRow::rowRelation).filter(oid -> oid != 0).collect(Collectors.toSet());
        Stream.concat(relations.stream().map(Relation::oid), types.stream().map(PostgresTypeLoader.TypeRow::relation)).forEach(rowRelations::remove);
        List<Relation> rowRelationDependencies = catalog.byOid(RELATIONS_BY_OID, rowRelations, row -> relation(row, true)).values().stream().flatMap(List::stream).toList();
        List<PostgresTypeLoader.TypeRow> rowTypeDependencies = PostgresTypeLoader.dependencyComposites(catalog, rowRelations);
        if (options.dependencies() == DependencyLoadMode.LOAD) {
            relations.addAll(rowRelationDependencies);
            types.addAll(rowTypeDependencies);
        }

        List<Long> relationOids = Stream.concat(relations.stream().map(Relation::oid), types.stream().map(PostgresTypeLoader.TypeRow::relation)).toList();
        Map<Long, List<Column>> columns = catalog.byOid(COLUMNS, relationOids, PostgresLoader::column);
        List<ObjectName> columnTypeNames = columns.values().stream().flatMap(List::stream).map(column -> column.type().name()).toList();
        PostgresTypeLoader.Domains domains = kinds.contains(ObjectKind.DOMAIN) || !columnTypeNames.isEmpty()
            ? PostgresTypeLoader.domains(catalog, schemas, options, leftOut, columnTypeNames)
            : new PostgresTypeLoader.Domains(List.of(), Set.of());
        ColumnTypes columnTypes = new ColumnTypes(domains.all());
        // A function's reference to its rows stays without the dependency it points to.
        Map<Long, Reference> rowTypes = new HashMap<>();
        Stream.concat(relations.stream(), rowRelationDependencies.stream())
            .forEach(relation -> rowTypes.put(relation.oid(), new Reference(relation.objectKind(), relation.name(), List.of(), Reference.Reason.ROW_TYPE)));
        Stream.concat(types.stream(), rowTypeDependencies.stream()).filter(PostgresTypeLoader.TypeRow::composite)
            .forEach(type -> rowTypes.put(type.relation(), new Reference(ObjectKind.TYPE, type.name(), List.of(), Reference.Reason.ROW_TYPE)));

        List<DatabaseObject> objects = new ArrayList<>();
        if (kinds.contains(ObjectKind.SCHEMA)) {
            objects.addAll(schemas(catalog, schemas));
        }
        objects.addAll(PostgresTypeLoader.enumsAndComposites(catalog, types, columns, columnTypes));
        if (kinds.contains(ObjectKind.TYPE)) {
            objects.addAll(PostgresTypeLoader.ranges(catalog, schemas, options, leftOut));
        }
        objects.addAll(domains.loaded());
        if (kinds.contains(ObjectKind.SEQUENCE)) {
            objects.addAll(sequences(catalog, schemas, options, leftOut));
        }
        objects.addAll(tables(catalog, relations.stream().filter(relation -> !relation.isView()).toList(), columns, columnTypes));
        objects.addAll(PostgresRoutineLoader.objects(catalog, routines, rowTypes));
        objects.addAll(views(catalog, relations.stream().filter(Relation::isView).toList(), columns, columnTypes));
        objects.addAll(PostgresForeignLoader.extensions(catalog, schemas, options));
        objects.addAll(PostgresForeignLoader.serversAndWrappers(catalog, selectedRelations.stream().map(Relation::server).filter(Objects::nonNull).toList(), kinds));
        List<Long> selectedOids = selectedRelations.stream().map(Relation::oid).toList();
        if (kinds.contains(ObjectKind.TRIGGER)) {
            objects.addAll(PostgresTriggerLoader.triggers(catalog, selectedOids));
        }
        if (kinds.contains(ObjectKind.RULE)) {
            objects.addAll(PostgresTriggerLoader.rules(catalog, selectedOids));
        }
        List<DatabaseObject> withEdges = new ArrayList<>(PostgresDependencyLoader.withEdges(catalog, schemas, PostgresAccessLoader.withAccess(catalog, schemas, objects)));
        if (kinds.contains(ObjectKind.EXTENSION) && options.dependencies() == DependencyLoadMode.LOAD) {
            withEdges.addAll(PostgresForeignLoader.dependencyExtensions(catalog, withEdges));
        }
        String searchPath = catalog.all(SEARCH_PATH, row -> row.getString(1)).getFirst();
        return new SchemaModel(Dialect.POSTGRESQL, schemas, withEdges, searchPath);
    }

    /** The references from columns to the loaded domains they are of. */
    record ColumnTypes(Set<ObjectName> domains)
    {

        List<Reference> of(List<Column> columns)
        {
            return columns.stream().map(column -> column.type().name()).filter(domains::contains).distinct()
                .map(domain -> new Reference(ObjectKind.DOMAIN, domain, List.of(), Reference.Reason.COLUMN_TYPE)).toList();
        }
    }

    /** The connection's current schema, the first one of its {@code search_path} that exists. */
    static List<String> defaultSchemas(Connection connection) throws SQLException
    {
        String schema = connection.getSchema();
        if (schema == null || schema.isEmpty()) {
            throw new SQLException("The connection has no current schema to load; name the schemas in the load options");
        }
        return List.of(schema);
    }

    private static List<Schema> schemas(PostgresCatalog catalog, List<String> schemas) throws SQLException
    {
        return catalog.inSchemas(SCHEMAS, schemas, row -> {
            String name = row.getString("nspname");
            String quoted = row.getString("quoted");
            return new Schema(new ObjectName(name, name, quoted, quoted), row.getString("comment"), null, false, List.of(), null, null);
        });
    }

    private static List<Sequence> sequences(PostgresCatalog catalog, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut) throws SQLException
    {
        Map<PostgresName, List<ObjectName>> serialColumnTables = new HashMap<>();
        for (ColumnDefault column : catalog.inSchemas(DEFAULTS, schemas, row -> new ColumnDefault(PostgresRows.objectName(row, "object"), row.getString("attname"), row.getString("expression")))) {
            PostgresName table = new PostgresName(column.table().schema(), column.table().name());
            SerialSequence.namedBy(table, column.name(), column.expression()).ifPresent(sequence -> {
                List<ObjectName> tables = serialColumnTables.computeIfAbsent(sequence, key -> new ArrayList<>());
                if (!tables.contains(column.table())) {
                    tables.add(column.table());
                }
            });
        }
        record SequenceRow(long oid, Sequence sequence)
        {
        }
        return catalog.inSchemas(SEQUENCES, schemas, row -> {
            ObjectName name = PostgresRows.objectName(row, "object");
            ObjectName owner = PostgresRows.nullableObjectName(row, "owner");
            return new SequenceRow(row.getLong("oid"), new Sequence(name, PostgresRows.dataType(row), row.getLong("seqstart"), row.getLong("seqincrement"), row.getLong("seqmin"),
                row.getLong("seqmax"), row.getBoolean("seqcycle"), serialColumnTables.getOrDefault(new PostgresName(name.schema(), name.name()), List.of()), row.getString("comment"),
                false, List.of(), row.getLong("seqcache"),
                owner == null ? null : new Sequence.OwnedBy(owner, Objects.requireNonNull(PostgresRows.identifier(row, "owner_column"))), null, null, false));
        }).stream()
            .filter(row -> options.selects(row.sequence().name().schema(), row.sequence().name().name()) && !leftOut.relations().contains(row.oid()))
            .map(SequenceRow::sequence).toList();
    }

    /** A column with a default. */
    private record ColumnDefault(ObjectName table, String name, String expression)
    {
    }

    /** A table or view as the query finds it. */
    private record Relation(long oid, ObjectName name, @Nullable String comment, String kind, boolean unlogged, boolean partition, @Nullable String partitionBound,
        @Nullable String partitionKey, @Nullable Identifier server, boolean dependency, List<CatalogOption> options, @Nullable ObjectName ofType,
        List<CatalogOption> foreignOptions)
    {

        boolean isView()
        {
            return kind.equals("v") || kind.equals("m");
        }

        ObjectKind objectKind()
        {
            return switch (kind) {
                case "v" -> ObjectKind.VIEW;
                case "m" -> ObjectKind.MATERIALIZED_VIEW;
                default -> ObjectKind.TABLE;
            };
        }
    }

    private static Relation relation(ResultSet row, boolean dependency) throws SQLException
    {
        return new Relation(row.getLong("oid"), PostgresRows.objectName(row, "object"), row.getString("comment"), row.getString("relkind"), row.getString("relpersistence").equals("u"),
            row.getBoolean("relispartition"), row.getString("partition_bound"), row.getString("partition_key"), PostgresRows.identifier(row, "server"), dependency,
            PostgresRows.options(row, "reloptions"), PostgresRows.nullableObjectName(row, "of_type"), PostgresRows.options(row, "ftoptions"));
    }

    private static Column column(ResultSet row) throws SQLException
    {
        String expression = row.getString("expression");
        Column.Generation generation = switch (row.getString("attgenerated")) {
            case "s" -> Column.Generation.STORED;
            case "v" -> Column.Generation.VIRTUAL;
            default -> Column.Generation.NONE;
        };
        Column.Identity identity = switch (row.getString("attidentity")) {
            case "a" -> Column.Identity.ALWAYS;
            case "d" -> Column.Identity.BY_DEFAULT;
            default -> Column.Identity.NONE;
        };
        ObjectName identitySequence = PostgresRows.nullableObjectName(row, "identity");
        Identifier notNull = PostgresRows.identifier(row, "not_null");
        return new Column(Objects.requireNonNull(PostgresRows.identifier(row, "attname")), PostgresRows.dataType(row), row.getString("collation"), identity, generation,
            row.getBoolean("attnotnull"), generation == Column.Generation.NONE ? expression : null, generation == Column.Generation.NONE ? null : expression, row.getString("comment"),
            identitySequence == null ? null : new Column.IdentitySequence(identitySequence, row.getLong("seqstart"), row.getLong("seqincrement"), row.getLong("seqmin"),
                row.getLong("seqmax"), row.getLong("seqcache"), row.getBoolean("seqcycle"), new DataType(row.getString("identity_type"),
                    new ObjectName("pg_catalog", row.getString("identity_type_name"), "pg_catalog", row.getString("identity_type_name")), false, null, null, null), null, false, null),
            row.getBoolean("attislocal"),
            notNull == null ? null : new Column.NotNullConstraint(notNull, row.getBoolean("not_null_no_inherit"), row.getBoolean("not_null_validated"), row.getBoolean("not_null_local")),
            false, false, null, false);
    }

    private static List<Table> tables(PostgresCatalog catalog, List<Relation> tables, Map<Long, List<Column>> columns, ColumnTypes columnTypes) throws SQLException
    {
        List<Long> oids = tables.stream().map(Relation::oid).toList();
        Map<Long, List<Table.Constraint>> constraints = catalog.byOid(CONSTRAINTS, oids, PostgresLoader::constraint);
        Map<Long, List<Index>> indexes = catalog.byOid(INDEXES, oids, PostgresLoader::index);
        Map<Long, List<ObjectName>> parents = catalog.byOid(PARENTS, oids, row -> PostgresRows.objectName(row, "parent"));
        List<Table> result = new ArrayList<>();
        for (Relation table : tables) {
            Table.Type type = switch (table.kind()) {
                case "p" -> Table.Type.PARTITIONED;
                case "f" -> Table.Type.FOREIGN;
                default -> Table.Type.ORDINARY;
            };
            List<Column> ofTable = columns.getOrDefault(table.oid(), List.of());
            result.add(new Table(table.name(), type, table.unlogged(), table.partition(), table.partitionBound(), table.partitionKey(), table.server(), ofTable,
                constraints.getOrDefault(table.oid(), List.of()), indexes.getOrDefault(table.oid(), List.of()), parents.getOrDefault(table.oid(), List.of()), table.comment(),
                table.dependency(), columnTypes.of(ofTable), null, null, List.of(), table.ofType(), table.foreignOptions(), null, false, false, List.of()));
        }
        return result;
    }

    private static Table.Constraint constraint(ResultSet row) throws SQLException
    {
        Table.ConstraintType type = switch (row.getString("contype")) {
            case "p" -> Table.ConstraintType.PRIMARY_KEY;
            case "u" -> Table.ConstraintType.UNIQUE;
            case "x" -> Table.ConstraintType.EXCLUSION;
            case "f" -> Table.ConstraintType.FOREIGN_KEY;
            default -> Table.ConstraintType.CHECK;
        };
        boolean foreignKey = type == Table.ConstraintType.FOREIGN_KEY;
        return new Table.Constraint(Objects.requireNonNull(PostgresRows.identifier(row, "conname")), type, row.getString("definition"),
            foreignKey ? PostgresRows.objectName(row, "referenced") : null, foreignKey ? row.getString("referenced") : null, PostgresRows.identifier(row, "used_index"),
            row.getInt("usable_indexes"), row.getBoolean("made_by_postgres"), row.getBoolean("conislocal"), row.getBoolean("convalidated"), row.getBoolean("from_parent_table"), List.of(), List.of(), List.of());
    }

    private static Index index(ResultSet row) throws SQLException
    {
        return new Index(Objects.requireNonNull(PostgresRows.identifier(row, "relname")), row.getString("definition"), List.of(), PostgresRows.identifier(row, "parent"), List.of(), false, null, true, null);
    }

    private static List<View> views(PostgresCatalog catalog, List<Relation> views, Map<Long, List<Column>> columns, ColumnTypes columnTypes) throws SQLException
    {
        List<Long> oids = views.stream().map(Relation::oid).toList();
        Map<Long, List<Index>> indexes = catalog.byOid(INDEXES, oids, PostgresLoader::index);
        Map<Long, List<String>> selects = catalog.byOid(SELECTS, oids, row -> row.getString("definition"));
        Map<Long, View> result = new LinkedHashMap<>();
        for (Relation view : views) {
            List<String> select = selects.get(view.oid());
            List<Column> ofView = columns.getOrDefault(view.oid(), List.of());
            String checkOption = view.options().stream().filter(option -> option.name().equals("check_option")).map(CatalogOption::value).findFirst().orElse(null);
            result.put(view.oid(), new View(view.name(), view.kind().equals("m"), ofView, select == null ? null : select.getFirst(), indexes.getOrDefault(view.oid(), List.of()),
                view.comment(), view.dependency(), columnTypes.of(ofView), null, null,
                view.options().stream().filter(option -> !option.name().equals("check_option")).toList(),
                checkOption == null ? null : checkOption.equals("cascaded") ? View.CheckOption.CASCADED : View.CheckOption.LOCAL, null));
        }
        return List.copyOf(result.values());
    }
}

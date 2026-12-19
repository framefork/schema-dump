package org.framefork.schema.dump.internal.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.CompositeType;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.EnumType;
import org.framefork.schema.dump.Event;
import org.framefork.schema.dump.Extension;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Index;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RangeType;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.Trigger;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.LoadEdges;
import org.jspecify.annotations.Nullable;

/**
 * The edges of {@link PostgresLoader}'s objects that the catalog records in {@code pg_depend}: what a view, a column default, a check, an index, a routine's
 * body or signature, an aggregate, a trigger, a rule, a domain, a range type, a foreign table or server uses. They are the same whichever kinds the
 * options load, as they come from the catalog.
 *
 * <p>The parts of an object point from the object: an index, a column default and a constraint from their table, the rule that makes a view from the
 * view. An array type points as its element type does. An edge to an object that an extension owns goes to the extension. An object that an extension
 * owns, loaded as a dependency or with {@link org.framefork.schema.dump.LoadOptions#extensionObjects()}, points to its extension with
 * {@link Reference.Reason#EXTENSION_OBJECT}. The objects of {@code pg_catalog} and {@code information_schema} are built in: no edge points to them.
 */
final class PostgresDependencyLoader
{

    /** Every object that an edge can start or end at, by the {@code pg_depend} columns that name it, with its kind, schema, name, table and routine. */
    private static final String OBJECTS = """
        WITH types AS (
            SELECT t.oid,
                CASE
                    WHEN t.typtype = 'd' THEN 'DOMAIN'
                    WHEN t.typtype IN ('e', 'r', 'm') THEN 'TYPE'
                    WHEN t.typtype = 'c' THEN CASE r.relkind WHEN 'c' THEN 'TYPE' WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED_VIEW' ELSE 'TABLE' END
                END AS kind,
                coalesce(mr.typnamespace, t.typnamespace) AS namespace, coalesce(mr.typname, r.relname, t.typname) AS name
            FROM pg_type t
            LEFT JOIN pg_class r ON r.oid = t.typrelid
            LEFT JOIN pg_range m ON t.typtype = 'm' AND m.rngmultitypid = t.oid
            LEFT JOIN pg_type mr ON mr.oid = m.rngtypid
        ),
        objects AS (
            SELECT 'pg_class'::regclass AS classid, c.oid AS objid,
                CASE c.relkind WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED_VIEW' WHEN 'S' THEN 'SEQUENCE' WHEN 'c' THEN 'TYPE' ELSE 'TABLE' END AS kind,
                c.relnamespace AS namespace, c.relname AS name, NULL::name AS parent, 0::oid AS routine, NULL::text AS part_kind, NULL::name AS part
            FROM pg_class c
            WHERE c.relkind IN ('r', 'p', 'f', 'v', 'm', 'S', 'c')
            UNION ALL
            SELECT 'pg_class'::regclass, i.indexrelid, CASE t.relkind WHEN 'm' THEN 'MATERIALIZED_VIEW' ELSE 'TABLE' END, t.relnamespace, t.relname, NULL, 0::oid, 'INDEX', x.relname
            FROM pg_index i
            JOIN pg_class t ON t.oid = i.indrelid
            JOIN pg_class x ON x.oid = i.indexrelid
            UNION ALL
            SELECT 'pg_type'::regclass, oid, kind, namespace, name, NULL, 0::oid, NULL, NULL
            FROM types
            WHERE kind IS NOT NULL
            UNION ALL
            SELECT 'pg_proc'::regclass, p.oid, CASE p.prokind WHEN 'p' THEN 'PROCEDURE' ELSE 'FUNCTION' END, p.pronamespace, p.proname, NULL, p.oid, NULL, NULL
            FROM pg_proc p
            UNION ALL
            SELECT 'pg_attrdef'::regclass, d.oid, CASE t.relkind WHEN 'v' THEN 'VIEW' ELSE 'TABLE' END, t.relnamespace, t.relname, NULL, 0::oid, NULL, NULL
            FROM pg_attrdef d
            JOIN pg_class t ON t.oid = d.adrelid
            UNION ALL
            SELECT 'pg_constraint'::regclass, k.oid, CASE WHEN k.contypid <> 0 THEN 'DOMAIN' ELSE 'TABLE' END, coalesce(t.relnamespace, y.typnamespace),
                coalesce(t.relname, y.typname), NULL, 0::oid, CASE WHEN k.conrelid <> 0 THEN 'CONSTRAINT' END, CASE WHEN k.conrelid <> 0 THEN k.conname END
            FROM pg_constraint k
            LEFT JOIN pg_class t ON t.oid = k.conrelid AND k.conrelid <> 0
            LEFT JOIN pg_type y ON y.oid = k.contypid AND k.contypid <> 0
            WHERE k.conrelid <> 0 OR k.contypid <> 0
            UNION ALL
            SELECT 'pg_rewrite'::regclass, w.oid,
                CASE WHEN w.rulename = '_RETURN' THEN CASE t.relkind WHEN 'm' THEN 'MATERIALIZED_VIEW' ELSE 'VIEW' END ELSE 'RULE' END, t.relnamespace,
                CASE WHEN w.rulename = '_RETURN' THEN t.relname ELSE w.rulename END, CASE WHEN w.rulename = '_RETURN' THEN NULL ELSE t.relname END, 0::oid, NULL, NULL
            FROM pg_rewrite w
            JOIN pg_class t ON t.oid = w.ev_class
            UNION ALL
            SELECT 'pg_policy'::regclass, p.oid, 'TABLE', t.relnamespace, t.relname, NULL, 0::oid, 'POLICY', p.polname
            FROM pg_policy p
            JOIN pg_class t ON t.oid = p.polrelid
            UNION ALL
            SELECT 'pg_trigger'::regclass, g.oid, 'TRIGGER', t.relnamespace, g.tgname, t.relname, 0::oid, NULL, NULL
            FROM pg_trigger g
            JOIN pg_class t ON t.oid = g.tgrelid
            UNION ALL
            SELECT 'pg_foreign_server'::regclass, s.oid, 'FOREIGN_SERVER', 0::oid, s.srvname, NULL, 0::oid, NULL, NULL
            FROM pg_foreign_server s
            UNION ALL
            SELECT 'pg_foreign_data_wrapper'::regclass, w.oid, 'FOREIGN_DATA_WRAPPER', 0::oid, w.fdwname, NULL, 0::oid, NULL, NULL
            FROM pg_foreign_data_wrapper w
            UNION ALL
            SELECT 'pg_extension'::regclass, e.oid, 'EXTENSION', e.extnamespace, e.extname, NULL, 0::oid, NULL, NULL
            FROM pg_extension e
        ),
        named AS (
            SELECT o.classid, o.objid, o.kind, coalesce(n.nspname, '') AS schema, o.name, o.parent, o.routine, o.part_kind, o.part
            FROM objects o
            LEFT JOIN pg_namespace n ON n.oid = o.namespace
        )
        """;

    /**
     * The edges of the objects of the schemas, and of the foreign servers and wrappers, which have no schema. An array type stands for its element type, an
     * object an extension owns for the extension.
     */
    private static final String EDGES = OBJECTS + """
        SELECT dep.kind AS dependent_kind, dep.schema AS dependent_schema, dep.name AS dependent_name, quote_ident(dep.schema) AS dependent_quoted_schema,
            quote_ident(dep.name) AS dependent_quoted_name, dep.parent AS dependent_parent, quote_ident(dep.parent) AS dependent_parent_quoted, dep.routine AS dependent_routine,
            dep.part_kind AS dependent_part_kind, dep.part AS dependent_part,
            coalesce(ext.kind, ref.kind) AS referenced_kind, coalesce(ext.schema, ref.schema) AS referenced_schema, coalesce(ext.name, ref.name) AS referenced_name,
            quote_ident(coalesce(ext.schema, ref.schema)) AS referenced_quoted_schema, quote_ident(coalesce(ext.name, ref.name)) AS referenced_quoted_name,
            CASE WHEN ext.kind IS NULL THEN ref.parent END AS referenced_parent, quote_ident(CASE WHEN ext.kind IS NULL THEN ref.parent END) AS referenced_parent_quoted,
            CASE WHEN ext.kind IS NULL THEN ref.routine ELSE 0 END AS referenced_routine, d.deptype,
            d.classid = 'pg_constraint'::regclass AND EXISTS (SELECT FROM pg_constraint k WHERE k.oid = d.objid AND k.contype = 'f') AS foreign_key,
            d.classid = 'pg_class'::regclass AND d.refclassid = 'pg_class'::regclass AS between_relations
        FROM pg_depend d
        JOIN named dep ON dep.classid = d.classid AND dep.objid = d.objid
        LEFT JOIN pg_type a ON d.refclassid = 'pg_type'::regclass AND a.oid = d.refobjid AND a.typelem <> 0
            AND EXISTS (SELECT FROM pg_type e WHERE e.oid = a.typelem AND e.typarray = a.oid)
        LEFT JOIN pg_depend m ON m.classid = d.refclassid AND m.objid = coalesce(a.typelem, d.refobjid) AND m.deptype = 'e'
        LEFT JOIN named ext ON ext.classid = 'pg_extension'::regclass AND ext.objid = m.refobjid
        LEFT JOIN named ref ON ref.classid = d.refclassid AND ref.objid = coalesce(a.typelem, d.refobjid)
        WHERE d.deptype IN ('n', 'a', 'e') AND dep.schema = ANY (?) AND coalesce(ext.kind, ref.kind) IS NOT NULL
            AND coalesce(ext.schema, ref.schema) NOT IN ('pg_catalog', 'information_schema', 'pg_toast')
        """;

    private static final String ARGUMENT_TYPES = """
        SELECT oid, proargtypes::oid[] AS types
        FROM pg_proc
        WHERE oid = ANY (?)
        """;

    /** The schemas of what no schema holds. */
    private static final String NO_SCHEMA = "";

    private PostgresDependencyLoader()
    {
    }

    /** An end of an edge as the query names it. */
    private record End(ObjectKind kind, ObjectName name, @Nullable ObjectName table, long routine)
    {
    }

    /**
     * @param part the index or table constraint that the edge starts at, as {@code INDEX:<name>} or {@code CONSTRAINT:<name>}, whose edges are its own and not
     *     its table's; null for an edge of the object itself
     */
    private record Edge(End dependent, End referenced, String deptype, boolean foreignKey, boolean betweenRelations, @Nullable String part)
    {
    }

    /** The objects, each with the edges of the catalog added to its own, after them, sorted and once each. */
    static List<DatabaseObject> withEdges(PostgresCatalog catalog, List<String> schemas, List<DatabaseObject> objects) throws SQLException
    {
        List<String> withNoSchema = Stream.concat(schemas.stream(), Stream.of(NO_SCHEMA)).toList();
        List<Edge> edges = catalog.inSchemas(EDGES, withNoSchema, PostgresDependencyLoader::edge);
        Set<Long> routines = new HashSet<>();
        edges.forEach(edge -> Stream.of(edge.dependent(), edge.referenced()).filter(end -> end.routine() != 0).forEach(end -> routines.add(end.routine())));
        Map<Long, List<DataType>> argumentTypes = argumentTypes(catalog, routines);

        Map<LoadEdges.Key, List<Reference>> added = new HashMap<>();
        Map<LoadEdges.Key, Map<String, List<Reference>>> addedToParts = new HashMap<>();
        for (Edge edge : edges) {
            LoadEdges.Key dependent = key(edge.dependent(), argumentTypes);
            LoadEdges.Key referenced = key(edge.referenced(), argumentTypes);
            Reference.Reason reason = reason(edge);
            if (reason == null || dependent.equals(referenced)) {
                continue;
            }
            Reference reference = new Reference(referenced.kind(), referenced.name(), referenced.argumentTypes(), reason);
            if (edge.part() == null) {
                added.computeIfAbsent(dependent, ignored -> new ArrayList<>()).add(reference);
            } else {
                addedToParts.computeIfAbsent(dependent, ignored -> new HashMap<>()).computeIfAbsent(edge.part(), ignored -> new ArrayList<>()).add(reference);
            }
        }
        List<DatabaseObject> result = new ArrayList<>(objects.size());
        for (DatabaseObject object : objects) {
            LoadEdges.Key key = LoadEdges.Key.of(Dialect.POSTGRESQL, object);
            List<Reference> more = new ArrayList<>(added.getOrDefault(key, List.of()));
            Map<String, List<Reference>> parts = new HashMap<>(addedToParts.getOrDefault(key, Map.of()));
            DatabaseObject withParts = switch (object) {
                case Table table -> withParts(table, parts);
                case View view -> withParts(view, parts);
                default -> object;
            };
            // The object holds the edges of its parts too, also of those that it does not hold as such, as the index of a constraint, but not of its policies,
            // which a file creates after everything else.
            addedToParts.getOrDefault(key, Map.of()).forEach((part, references) -> {
                if (!part.startsWith("POLICY:")) {
                    more.addAll(references);
                }
            });
            if (more.isEmpty()) {
                result.add(withParts);
                continue;
            }
            result.add(withDependsOn(withParts, merged(withParts.dependsOn(), more)));
        }
        return result;
    }

    /** The references, then the others sorted, once each. */
    private static List<Reference> merged(List<Reference> references, List<Reference> others)
    {
        Set<Reference> result = new LinkedHashSet<>(references);
        others.stream().sorted(ORDER).forEach(result::add);
        return List.copyOf(result);
    }

    /** The table with the edges of its indexes and constraints, which it takes out of {@code parts}. */
    private static Table withParts(Table table, Map<String, List<Reference>> parts)
    {
        if (parts.isEmpty()) {
            return table;
        }
        List<Index> indexes = table.indexes().stream().map(index -> withParts(index, parts)).toList();
        List<Table.Constraint> constraints = table.constraints().stream().map(constraint -> {
            List<Reference> own = parts.remove("CONSTRAINT:" + constraint.name().name());
            return own == null ? constraint : new Table.Constraint(constraint.name(), constraint.type(), constraint.definition(), constraint.referencedTable(),
                constraint.referencedTableInDefinition(), constraint.index(), constraint.matchingUniqueIndexes(), constraint.implicit(), constraint.local(), constraint.validated(),
                constraint.fromParentTable(), merged(constraint.dependsOn(), own), constraint.columns(), constraint.referencedColumns());
        }).toList();
        List<Table.Policy> policies = table.policies().stream().map(policy -> {
            List<Reference> own = parts.remove("POLICY:" + policy.name().name());
            return own == null ? policy : new Table.Policy(policy.name(), policy.permissive(), policy.command(), policy.roles(), policy.using(), policy.withCheck(),
                merged(policy.dependsOn(), own));
        }).toList();
        Table result = withParts(table, constraints, indexes, table.dependsOn());
        return new Table(result.name(), result.type(), result.unlogged(), result.partition(), result.partitionBound(), result.partitionKey(), result.server(), result.columns(),
            result.constraints(), result.indexes(), result.parents(), result.comment(), result.dependency(), result.dependsOn(), result.showCreate(), result.autoIncrement(),
            result.options(), result.ofType(), result.foreignOptions(), result.access(), result.rowSecurity(), result.forceRowSecurity(), policies);
    }

    /** The table with other constraints, indexes and edges. */
    static Table withParts(Table table, List<Table.Constraint> constraints, List<Index> indexes, List<Reference> dependsOn)
    {
        return new Table(table.name(), table.type(), table.unlogged(), table.partition(), table.partitionBound(), table.partitionKey(), table.server(), table.columns(),
            constraints, indexes, table.parents(), table.comment(), table.dependency(), dependsOn, table.showCreate(), table.autoIncrement(), table.options(),
            table.ofType(), table.foreignOptions(), table.access(), table.rowSecurity(), table.forceRowSecurity(), table.policies());
    }

    /** The view with the edges of its indexes, which it takes out of {@code parts}. */
    private static View withParts(View view, Map<String, List<Reference>> parts)
    {
        if (parts.isEmpty()) {
            return view;
        }
        return new View(view.name(), view.materialized(), view.columns(), view.definition(), view.indexes().stream().map(index -> withParts(index, parts)).toList(),
            view.comment(), view.dependency(), view.dependsOn(), view.showCreate(), view.definer(), view.options(), view.checkOption(), view.access());
    }

    private static Index withParts(Index index, Map<String, List<Reference>> parts)
    {
        List<Reference> own = parts.remove("INDEX:" + index.name().name());
        return own == null ? index : new Index(index.name(), index.definition(), merged(index.dependsOn(), own), index.parent(), index.parts(), index.unique(),
            index.method(), index.visible(), index.comment());
    }

    /** By reason, then kind, schema and name, then argument types. */
    private static final Comparator<Reference> ORDER = Comparator.comparing(Reference::reason).thenComparing(Reference::kind)
        .thenComparing(reference -> reference.name().schema()).thenComparing(reference -> reference.name().name())
        .thenComparing(reference -> reference.argumentTypes().stream().map(DataType::sql).collect(Collectors.joining(",")));

    /**
     * Why the dependent object needs the referenced one, or null for an edge the model does not record, such as one to a trigger. A foreign key's edge to
     * the table it references, the edge from a sequence to the table whose column owns it, and the edge from a table to the one it inherits from have
     * reasons of their own.
     */
    private static Reference.@Nullable Reason reason(Edge edge)
    {
        ObjectKind dependent = edge.dependent().kind();
        return switch (edge.referenced().kind()) {
            case EXTENSION -> edge.deptype().equals("e") ? Reference.Reason.EXTENSION_OBJECT : Reference.Reason.EXTENSION_MEMBER;
            case TABLE -> edge.foreignKey() ? Reference.Reason.FOREIGN_KEY
                : dependent == ObjectKind.SEQUENCE && edge.deptype().equals("a") ? Reference.Reason.OWNED_BY
                : dependent == ObjectKind.TABLE && edge.betweenRelations() ? Reference.Reason.INHERITANCE
                : Reference.Reason.RELATION_USAGE;
            case VIEW, MATERIALIZED_VIEW, SEQUENCE -> edge.foreignKey() ? null : Reference.Reason.RELATION_USAGE;
            case TYPE, DOMAIN -> Reference.Reason.TYPE_USAGE;
            case FUNCTION, PROCEDURE -> Reference.Reason.ROUTINE_USAGE;
            case FOREIGN_SERVER, FOREIGN_DATA_WRAPPER -> Reference.Reason.SERVER_USAGE;
            case SCHEMA, TRIGGER, RULE, EVENT -> null;
        };
    }

    private static Edge edge(ResultSet row) throws SQLException
    {
        String partKind = row.getString("dependent_part_kind");
        return new Edge(end(row, "dependent"), end(row, "referenced"), row.getString("deptype"), row.getBoolean("foreign_key"), row.getBoolean("between_relations"),
            partKind == null ? null : partKind + ":" + row.getString("dependent_part"));
    }

    private static End end(ResultSet row, String prefix) throws SQLException
    {
        ObjectName name = PostgresRows.objectName(row, prefix);
        String parent = row.getString(prefix + "_parent");
        ObjectName table = parent == null ? null : new ObjectName(name.schema(), parent, name.quotedSchema(), row.getString(prefix + "_parent_quoted"));
        return new End(ObjectKind.valueOf(row.getString(prefix + "_kind")), name, table, row.getLong(prefix + "_routine"));
    }

    private static LoadEdges.Key key(End end, Map<Long, List<DataType>> argumentTypes)
    {
        return new LoadEdges.Key(end.kind(), end.name(), end.table(), end.routine() == 0 ? List.of() : argumentTypes.getOrDefault(end.routine(), List.of()));
    }

    /** The input argument types of the routines, by their OIDs, as {@link Routine#argumentTypes()} holds them. */
    static Map<Long, List<DataType>> argumentTypes(PostgresCatalog catalog, Set<Long> routines) throws SQLException
    {
        Map<Long, List<Long>> typeOids = new LinkedHashMap<>();
        catalog.byOid(ARGUMENT_TYPES, routines, row -> {
            List<Long> types = new ArrayList<>();
            for (Object type : (Object[]) row.getArray("types").getArray()) {
                types.add(((Number) type).longValue());
            }
            return types;
        }).forEach((oid, rows) -> typeOids.put(oid, rows.getFirst()));
        Map<Long, DataType> types = PostgresTypeLoader.dataTypes(catalog, typeOids.values().stream().flatMap(List::stream).collect(Collectors.toSet()));
        Map<Long, List<DataType>> result = new HashMap<>();
        typeOids.forEach((oid, oids) -> result.put(oid, oids.stream().map(types::get).toList()));
        return result;
    }

    /** The object with other edges. */
    static DatabaseObject withDependsOn(DatabaseObject object, List<Reference> dependsOn)
    {
        return switch (object) {
            case Schema schema -> new Schema(schema.name(), schema.comment(), schema.defaultCollation(), schema.dependency(), dependsOn, schema.access(), schema.defaultCharacterSet());
            case EnumType type -> new EnumType(type.name(), type.labels(), type.comment(), type.dependency(), dependsOn, type.access());
            case CompositeType type -> new CompositeType(type.name(), type.attributes(), type.comment(), type.dependency(), dependsOn, type.access());
            case RangeType range -> new RangeType(range.name(), range.subtype(), range.multirange(), range.multirangeSelected(), range.arrayType(), range.comment(),
                range.dependency(), dependsOn, range.access());
            case Domain domain -> new Domain(domain.name(), domain.baseType(), domain.collation(), domain.notNull(), domain.checks(), domain.defaultValue(), domain.comment(),
                domain.dependency(), dependsOn, domain.access());
            case Sequence sequence -> new Sequence(sequence.name(), sequence.dataType(), sequence.start(), sequence.increment(), sequence.minValue(), sequence.maxValue(),
                sequence.cycle(), sequence.serialColumnTables(), sequence.comment(), sequence.dependency(), dependsOn, sequence.cache(), sequence.ownedBy(), sequence.access(),
                sequence.lastValue(), sequence.called());
            case Table table -> withParts(table, table.constraints(), table.indexes(), dependsOn);
            case View view -> new View(view.name(), view.materialized(), view.columns(), view.definition(), view.indexes(), view.comment(), view.dependency(), dependsOn,
                view.showCreate(), view.definer(), view.options(), view.checkOption(), view.access());
            case Routine routine -> new Routine(routine.name(), routine.type(), routine.parameters(), routine.returnType(), routine.returnsSet(), routine.rowType(),
                routine.overload(), routine.argumentOrder(), routine.aggregate(), routine.definition(), routine.definitionArguments(), routine.definitionResult(),
                routine.sqlBody(), routine.comment(), routine.dependency(), dependsOn, routine.language(), routine.sqlMode(), routine.access(), routine.definer());
            case Extension extension -> new Extension(extension.name(), extension.version(), extension.comment(), extension.dependency(), dependsOn);
            case ForeignDataWrapper wrapper -> new ForeignDataWrapper(wrapper.name(), wrapper.handler(), wrapper.validator(), wrapper.options(), wrapper.comment(),
                wrapper.dependency(), dependsOn, wrapper.access());
            case ForeignServer server -> new ForeignServer(server.name(), server.wrapper(), server.type(), server.version(), server.options(), server.comment(),
                server.dependency(), dependsOn, server.access());
            case Trigger trigger -> new Trigger(trigger.name(), trigger.table(), trigger.definition(), trigger.state(), trigger.constraint(), trigger.comment(),
                trigger.dependency(), dependsOn, trigger.clonedFrom(), trigger.action(), trigger.definer(), trigger.sqlMode());
            case Rule rule -> new Rule(rule.name(), rule.table(), rule.definition(), rule.state(), rule.comment(), rule.dependency(), dependsOn);
            case Event event -> new Event(event.name(), event.definition(), event.definer(), event.sqlMode(), event.timeZone(), event.comment(), event.dependency(), dependsOn);
        };
    }
}

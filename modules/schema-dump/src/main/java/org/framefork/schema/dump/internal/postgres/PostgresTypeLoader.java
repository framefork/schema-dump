package org.framefork.schema.dump.internal.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.CompositeType;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DependencyLoadMode;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.EnumType;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RangeType;
import org.framefork.schema.dump.Reference;
import org.jspecify.annotations.Nullable;

/** The user-defined types' part of {@link PostgresLoader}: enums, composite types, range types and domains. */
final class PostgresTypeLoader
{

    private static final String SELECT_TYPES = """
        SELECT t.oid, n.nspname AS object_schema, t.typname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(t.typname) AS object_quoted_name,
            obj_description(t.oid, 'pg_type') AS comment, t.typtype, t.typrelid
        FROM pg_type t
        JOIN pg_namespace n ON n.oid = t.typnamespace
        LEFT JOIN pg_class c ON c.oid = t.typrelid
        """;

    /** Enums and composite types, without the row types of tables. */
    private static final String TYPES = SELECT_TYPES + "WHERE n.nspname = ANY (?) AND (t.typtype = 'e' OR (t.typtype = 'c' AND c.relkind = 'c'))";

    /** Composite types by the OIDs of their relations. */
    private static final String COMPOSITES = SELECT_TYPES.replace("SELECT t.oid,", "SELECT c.oid,") + "WHERE c.oid = ANY (?) AND c.relkind = 'c'";

    /** The range types, whose multirange types can be in another schema. */
    private static final String RANGES = """
        SELECT t.oid, n.nspname AS object_schema, t.typname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(t.typname) AS object_quoted_name,
            obj_description(t.oid, 'pg_type') AS comment, r.rngsubtype,
            mn.nspname AS multirange_schema, m.typname AS multirange_name, quote_ident(mn.nspname) AS multirange_quoted_schema, quote_ident(m.typname) AS multirange_quoted_name,
            an.nspname AS array_schema, a.typname AS array_name, quote_ident(an.nspname) AS array_quoted_schema, quote_ident(a.typname) AS array_quoted_name
        FROM pg_range r
        JOIN pg_type t ON t.oid = r.rngtypid
        JOIN pg_namespace n ON n.oid = t.typnamespace
        JOIN pg_type m ON m.oid = r.rngmultitypid
        JOIN pg_namespace mn ON mn.oid = m.typnamespace
        JOIN pg_type a ON a.oid = t.typarray
        JOIN pg_namespace an ON an.oid = a.typnamespace
        WHERE n.nspname = ANY (?)
        """;

    /** Types without arguments, by their OIDs. */
    private static final String TYPE_NAMES = """
        SELECT t.oid, format_type(t.oid, NULL) AS formatted_type, CASE WHEN e.oid <> t.oid THEN 1 ELSE 0 END AS dimensions,
            %s
        FROM pg_type t
        JOIN pg_namespace tn ON tn.oid = t.typnamespace
        JOIN %s
        JOIN pg_namespace en ON en.oid = e.typnamespace
        WHERE t.oid = ANY (?)
        """.formatted(PostgresRows.TYPE_COLUMNS, PostgresRows.ELEMENT_TYPE);

    private static final String LABELS = """
        SELECT enumtypid, enumlabel
        FROM pg_enum
        WHERE enumtypid = ANY (?)
        ORDER BY enumtypid, enumsortorder
        """;

    /** Of every schema. The base type is {@code t}. */
    private static final String DOMAINS = """
        SELECT d.oid, n.nspname AS object_schema, d.typname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(d.typname) AS object_quoted_name,
            obj_description(d.oid, 'pg_type') AS comment, format_type(d.typbasetype, d.typtypmod) AS formatted_type,
            CASE WHEN e.oid <> t.oid THEN greatest(1, d.typndims) ELSE 0 END AS dimensions,
            CASE WHEN d.typcollation <> t.typcollation THEN quote_ident(cn.nspname) || '.' || quote_ident(co.collname) END AS collation,
            d.typnotnull, d.typdefault,
            %s
        FROM pg_type d
        JOIN pg_namespace n ON n.oid = d.typnamespace
        JOIN pg_type t ON t.oid = d.typbasetype
        JOIN pg_namespace tn ON tn.oid = t.typnamespace
        JOIN %s
        JOIN pg_namespace en ON en.oid = e.typnamespace
        LEFT JOIN pg_collation co ON co.oid = d.typcollation
        LEFT JOIN pg_namespace cn ON cn.oid = co.collnamespace
        WHERE d.typtype = 'd'
        """.formatted(PostgresRows.TYPE_COLUMNS, PostgresRows.ELEMENT_TYPE);

    private static final String CHECKS = """
        SELECT contypid, conname, quote_ident(conname) AS conname_quoted, pg_get_constraintdef(oid) AS definition, convalidated
        FROM pg_constraint
        WHERE contypid = ANY (?) AND contype = 'c'
        ORDER BY contypid, conname
        """;

    private PostgresTypeLoader()
    {
    }

    /**
     * An enum or a composite type as the query finds it.
     *
     * @param relation the OID of the relation of a composite type, 0 for an enum
     */
    record TypeRow(long oid, ObjectName name, @Nullable String comment, boolean composite, long relation, boolean dependency)
    {
    }

    /** The data types by their OIDs. */
    static Map<Long, DataType> dataTypes(PostgresCatalog catalog, Collection<Long> oids) throws SQLException
    {
        Map<Long, DataType> result = new HashMap<>();
        catalog.byOid(TYPE_NAMES, oids, PostgresRows::dataType).forEach((oid, types) -> result.put(oid, types.getFirst()));
        return result;
    }

    /** The enums and composite types the options select. */
    static List<TypeRow> types(PostgresCatalog catalog, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut) throws SQLException
    {
        return catalog.inSchemas(TYPES, schemas, row -> typeRow(row, false)).stream()
            .filter(type -> options.selects(type.name().schema(), type.name().name()) && !leftOut.types().contains(type.oid())).toList();
    }

    /** The composite types among these relations, which a selected function returns rows of. */
    static List<TypeRow> dependencyComposites(PostgresCatalog catalog, Collection<Long> relations) throws SQLException
    {
        return catalog.byOid(COMPOSITES, relations, row -> typeRow(row, true)).values().stream().flatMap(List::stream).toList();
    }

    private static TypeRow typeRow(ResultSet row, boolean dependency) throws SQLException
    {
        return new TypeRow(row.getLong(1), PostgresRows.objectName(row, "object"), row.getString("comment"), row.getString("typtype").equals("c"), row.getLong("typrelid"), dependency);
    }

    /** @param columns the columns of the composite types, by the OIDs of their relations */
    static List<DatabaseObject> enumsAndComposites(PostgresCatalog catalog, List<TypeRow> types, Map<Long, List<Column>> columns, PostgresLoader.ColumnTypes columnTypes)
        throws SQLException
    {
        Map<Long, List<String>> labels = catalog.byOid(LABELS, types.stream().filter(type -> !type.composite()).map(TypeRow::oid).toList(), row -> row.getString("enumlabel"));
        List<DatabaseObject> result = new ArrayList<>();
        for (TypeRow type : types) {
            List<Column> attributes = columns.getOrDefault(type.relation(), List.of());
            result.add(type.composite()
                ? new CompositeType(type.name(), attributes, type.comment(), type.dependency(), columnTypes.of(attributes), null)
                : new EnumType(type.name(), labels.getOrDefault(type.oid(), List.of()), type.comment(), type.dependency(), List.of(), null));
        }
        return result;
    }

    /**
     * The range types that the options select, or whose multirange type they select. A range type of which only the multirange type is selected is a
     * dependency.
     */
    static List<RangeType> ranges(PostgresCatalog catalog, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut) throws SQLException
    {
        record Range(long oid, ObjectName name, @Nullable String comment, long subtype, ObjectName multirange, ObjectName arrayType)
        {
        }
        List<Range> ranges = catalog.inSchemas(RANGES, schemas, row -> new Range(row.getLong("oid"), PostgresRows.objectName(row, "object"), row.getString("comment"),
            row.getLong("rngsubtype"), PostgresRows.objectName(row, "multirange"), PostgresRows.objectName(row, "array")));
        Map<Long, DataType> subtypes = dataTypes(catalog, ranges.stream().map(Range::subtype).toList());
        List<RangeType> result = new ArrayList<>();
        for (Range range : ranges) {
            boolean selected = options.selects(range.name().schema(), range.name().name());
            // PostgreSQL creates the functions of the multirange type in the schema of the range type.
            boolean multirangeSelected = options.selects(range.name().schema(), range.multirange().name());
            if (leftOut.types().contains(range.oid()) || (!selected && !multirangeSelected) || (!selected && options.dependencies() == DependencyLoadMode.IGNORE)) {
                continue;
            }
            DataType subtype = Objects.requireNonNull(subtypes.get(range.subtype()), "the subtype of a range type");
            result.add(new RangeType(range.name(), subtype, range.multirange(), multirangeSelected, range.arrayType(), range.comment(), !selected, List.of(), null));
        }
        return result;
    }

    private record DomainRow(long oid, Domain domain)
    {
    }

    /**
     * The domains of the database.
     *
     * @param loaded the domains the options select, and with {@link DependencyLoadMode#LOAD} the other domains that those or the loaded columns are of, as
     *     dependencies
     * @param all the names of every domain of the database, which a reference to a domain points to, loaded or not
     */
    record Domains(List<Domain> loaded, Set<ObjectName> all)
    {
    }

    /** @param usedTypes the types of the loaded columns */
    static Domains domains(PostgresCatalog catalog, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut, Collection<ObjectName> usedTypes)
        throws SQLException
    {
        Map<ObjectName, DomainRow> all = new LinkedHashMap<>();
        for (DomainRow domain : catalog.all(DOMAINS, row -> domainRow(row, schemas, options, leftOut))) {
            all.put(domain.domain().name(), domain);
        }

        Map<ObjectName, DomainRow> loaded = new LinkedHashMap<>();
        boolean withDependencies = options.dependencies() == DependencyLoadMode.LOAD;
        Deque<ObjectName> found = new ArrayDeque<>(withDependencies ? usedTypes : List.of());
        all.values().stream().filter(domain -> !domain.domain().dependency()).map(domain -> domain.domain().name()).forEach(found::add);
        while (!found.isEmpty()) {
            DomainRow domain = all.get(found.remove());
            if (domain != null && (withDependencies || !domain.domain().dependency()) && loaded.putIfAbsent(domain.domain().name(), domain) == null) {
                found.add(domain.domain().baseType().name());
            }
        }

        Map<Long, List<Domain.Check>> checks = catalog.byOid(CHECKS, loaded.values().stream().map(DomainRow::oid).toList(),
            row -> new Domain.Check(Objects.requireNonNull(PostgresRows.identifier(row, "conname")), row.getString("definition"), row.getBoolean("convalidated")));
        List<Domain> result = new ArrayList<>();
        for (DomainRow row : loaded.values()) {
            Domain domain = row.domain();
            ObjectName base = domain.baseType().name();
            List<Reference> dependsOn = all.containsKey(base) ? List.of(new Reference(ObjectKind.DOMAIN, base, List.of(), Reference.Reason.BASE_TYPE)) : List.of();
            result.add(new Domain(domain.name(), domain.baseType(), domain.collation(), domain.notNull(), checks.getOrDefault(row.oid(), List.of()), domain.defaultValue(),
                domain.comment(), domain.dependency(), dependsOn, null));
        }
        return new Domains(result, Set.copyOf(all.keySet()));
    }

    private static DomainRow domainRow(ResultSet row, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut) throws SQLException
    {
        ObjectName name = PostgresRows.objectName(row, "object");
        long oid = row.getLong("oid");
        boolean selected = options.kinds().contains(ObjectKind.DOMAIN) && schemas.contains(name.schema()) && options.selects(name.schema(), name.name())
            && !leftOut.types().contains(oid);
        return new DomainRow(oid, new Domain(name, PostgresRows.dataType(row), row.getString("collation"), row.getBoolean("typnotnull"), List.of(), row.getString("typdefault"),
            row.getString("comment"), !selected, List.of(), null));
    }
}

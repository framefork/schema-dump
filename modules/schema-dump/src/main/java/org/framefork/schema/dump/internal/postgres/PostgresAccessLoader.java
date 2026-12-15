package org.framefork.schema.dump.internal.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.framefork.schema.dump.Access;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.CompositeType;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.EnumType;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RangeType;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.LoadEdges;
import org.jspecify.annotations.Nullable;

/**
 * The owners, privileges, row-level security and sequence values' part of {@link PostgresLoader}, which it adds to the objects it loaded. These are facts
 * of the database's state and its roles, which a file states only on the render options that ask for them.
 */
final class PostgresAccessLoader
{

    /** The privileges of {@code acl}, or of the default access control list of the object type {@code type} and the owner {@code owner} when it is null. */
    private static final String PRIVILEGES = """
            ARRAY(SELECT coalesce(g.rolname, '') FROM aclexplode(%1$s) a LEFT JOIN pg_roles g ON g.oid = a.grantor LEFT JOIN pg_roles r ON r.oid = a.grantee
                ORDER BY coalesce(r.rolname, ''), a.privilege_type) AS %2$s_grantors,
            ARRAY(SELECT coalesce(r.rolname, '') FROM aclexplode(%1$s) a LEFT JOIN pg_roles r ON r.oid = a.grantee ORDER BY coalesce(r.rolname, ''), a.privilege_type)
                AS %2$s_grantees,
            ARRAY(SELECT a.privilege_type FROM aclexplode(%1$s) a LEFT JOIN pg_roles r ON r.oid = a.grantee ORDER BY coalesce(r.rolname, ''), a.privilege_type)
                AS %2$s_privileges,
            ARRAY(SELECT a.is_grantable FROM aclexplode(%1$s) a LEFT JOIN pg_roles r ON r.oid = a.grantee ORDER BY coalesce(r.rolname, ''), a.privilege_type)
                AS %2$s_grantables""";

    /**
     * Every object of the schemas that has an owner, and the foreign-data wrappers and servers, with its owner, its privileges, and the ones it has without
     * any {@code GRANT} or {@code REVOKE}: its initial privileges where {@code pg_init_privs} has them, as for the schema {@code public}, which a new
     * database has with them, else the default ones.
     */
    private static final String ACCESS = """
        WITH s AS (SELECT unnest(?::text[]) AS nspname),
        items AS (
            SELECT CASE c.relkind WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED_VIEW' WHEN 'S' THEN 'SEQUENCE' ELSE 'TABLE' END AS kind, n.nspname AS schema,
                c.relname AS name, 0::oid AS routine, c.relowner AS owner, c.relacl AS acl, CASE c.relkind WHEN 'S' THEN 's' ELSE 'r' END AS type,
                c.oid, 'pg_class'::regclass AS classoid
            FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE c.relkind IN ('r', 'p', 'f', 'v', 'm', 'S') AND n.nspname IN (SELECT nspname FROM s)
            UNION ALL
            SELECT CASE t.typtype WHEN 'd' THEN 'DOMAIN' ELSE 'TYPE' END, n.nspname, t.typname, 0::oid, t.typowner, t.typacl, 'T', t.oid, 'pg_type'::regclass
            FROM pg_type t
            JOIN pg_namespace n ON n.oid = t.typnamespace
            LEFT JOIN pg_class r ON r.oid = t.typrelid
            WHERE n.nspname IN (SELECT nspname FROM s) AND (t.typtype IN ('e', 'r', 'd') OR (t.typtype = 'c' AND r.relkind = 'c'))
            UNION ALL
            SELECT CASE p.prokind WHEN 'p' THEN 'PROCEDURE' ELSE 'FUNCTION' END, n.nspname, p.proname, p.oid, p.proowner, p.proacl, 'f', p.oid, 'pg_proc'::regclass
            FROM pg_proc p
            JOIN pg_namespace n ON n.oid = p.pronamespace
            WHERE n.nspname IN (SELECT nspname FROM s)
            UNION ALL
            SELECT 'SCHEMA', n.nspname, n.nspname, 0::oid, n.nspowner, n.nspacl, 'n', n.oid, 'pg_namespace'::regclass
            FROM pg_namespace n
            WHERE n.nspname IN (SELECT nspname FROM s)
            UNION ALL
            SELECT 'FOREIGN_DATA_WRAPPER', '', w.fdwname, 0::oid, w.fdwowner, w.fdwacl, 'F', w.oid, 'pg_foreign_data_wrapper'::regclass
            FROM pg_foreign_data_wrapper w
            UNION ALL
            SELECT 'FOREIGN_SERVER', '', v.srvname, 0::oid, v.srvowner, v.srvacl, 'S', v.oid, 'pg_foreign_server'::regclass
            FROM pg_foreign_server v
        )
        SELECT i.kind, i.schema AS object_schema, i.name AS object_name, CASE WHEN i.schema = '' THEN '' ELSE quote_ident(i.schema) END AS object_quoted_schema,
            quote_ident(i.name) AS object_quoted_name, i.routine,
            o.rolname AS owner,
            %s,
            %s
        FROM items i
        JOIN pg_roles o ON o.oid = i.owner
        LEFT JOIN pg_init_privs ip ON ip.objoid = i.oid AND ip.classoid = i.classoid AND ip.objsubid = 0
        """.formatted(PRIVILEGES.formatted("coalesce(i.acl, acldefault(i.type::\"char\", i.owner))", "acl"),
        PRIVILEGES.formatted("coalesce(ip.initprivs, acldefault(i.type::\"char\", i.owner))", "default"));

    /** The privileges of the columns of the schemas' relations that have any. */
    private static final String COLUMN_ACCESS = """
        SELECT CASE c.relkind WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED_VIEW' ELSE 'TABLE' END AS kind, n.nspname AS object_schema, c.relname AS object_name,
            quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name, a.attname, quote_ident(a.attname) AS attname_quoted,
            %s
        FROM pg_attribute a
        JOIN pg_class c ON c.oid = a.attrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = ANY (?) AND a.attacl IS NOT NULL AND a.attnum > 0 AND NOT a.attisdropped
        ORDER BY n.nspname, c.relname, a.attnum
        """.formatted(PRIVILEGES.formatted("a.attacl", "acl"));

    /** The row-level security of the schemas' tables, and their policies. */
    private static final String SECURITY = """
        SELECT n.nspname AS object_schema, c.relname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name,
            c.relrowsecurity, c.relforcerowsecurity
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = ANY (?) AND c.relkind IN ('r', 'p') AND (c.relrowsecurity OR c.relforcerowsecurity OR EXISTS (SELECT FROM pg_policy p WHERE p.polrelid = c.oid))
        """;

    private static final String POLICIES = """
        SELECT n.nspname AS object_schema, c.relname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(c.relname) AS object_quoted_name,
            p.polname, quote_ident(p.polname) AS polname_quoted, p.polpermissive, p.polcmd,
            ARRAY(SELECT CASE WHEN r.role = 0 THEN 'PUBLIC' ELSE quote_ident(g.rolname) END FROM unnest(p.polroles) AS r (role) LEFT JOIN pg_roles g ON g.oid = r.role
                ORDER BY 1) AS roles,
            pg_get_expr(p.polqual, p.polrelid) AS using_expression, pg_get_expr(p.polwithcheck, p.polrelid) AS check_expression
        FROM pg_policy p
        JOIN pg_class c ON c.oid = p.polrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = ANY (?)
        ORDER BY n.nspname, c.relname, p.polname
        """;

    /** Of the sequences of the names, the ones the connection's user may read: it needs {@code USAGE} on the schema and {@code SELECT} on the sequence. */
    private static final String READABLE_SEQUENCES = """
        SELECT format('%I.%I', n.nspname, c.relname)
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE c.relkind = 'S' AND format('%I.%I', n.nspname, c.relname) = ANY (?::text[])
            -- PostgreSQL may check the privilege before the kind, and has_sequence_privilege fails on a relation that is no sequence.
            AND CASE WHEN c.relkind = 'S' THEN has_schema_privilege(n.oid, 'USAGE') AND has_sequence_privilege(c.oid, 'SELECT') ELSE false END
        """;

    private PostgresAccessLoader()
    {
    }

    private record Item(LoadEdges.Key key, long routine, Access access)
    {
    }

    /** The objects with their owners, privileges, row-level security and sequence values. */
    static List<DatabaseObject> withAccess(PostgresCatalog catalog, List<String> schemas, List<DatabaseObject> objects) throws SQLException
    {
        List<String> withNoSchema = Stream.concat(schemas.stream(), Stream.of("")).toList();
        List<Item> items = catalog.inSchemas(ACCESS, withNoSchema, row -> new Item(new LoadEdges.Key(ObjectKind.valueOf(row.getString("kind")),
            PostgresRows.objectName(row, "object"), null, List.of()), row.getLong("routine"), new Access(row.getString("owner"), privileges(row, "acl", null),
            privileges(row, "default", null))));
        Set<Long> routines = new HashSet<>();
        items.stream().filter(item -> item.routine() != 0).forEach(item -> routines.add(item.routine()));
        Map<Long, List<DataType>> argumentTypes = PostgresDependencyLoader.argumentTypes(catalog, routines);
        Map<LoadEdges.Key, Access> access = new HashMap<>();
        for (Item item : items) {
            LoadEdges.Key key = item.routine() == 0 ? item.key()
                : new LoadEdges.Key(item.key().kind(), item.key().name(), null, argumentTypes.getOrDefault(item.routine(), List.of()));
            access.put(key, item.access());
        }
        Map<LoadEdges.Key, List<Access.Privilege>> columns = new HashMap<>();
        for (ColumnPrivileges column : catalog.inSchemas(COLUMN_ACCESS, schemas, row -> new ColumnPrivileges(new LoadEdges.Key(ObjectKind.valueOf(row.getString("kind")),
            PostgresRows.objectName(row, "object"), null, List.of()), privileges(row, "acl", Objects.requireNonNull(PostgresRows.identifier(row, "attname")))))) {
            columns.computeIfAbsent(column.relation(), ignored -> new ArrayList<>()).addAll(column.privileges());
        }
        Map<ObjectName, Security> security = new HashMap<>();
        for (Security each : catalog.inSchemas(SECURITY, schemas, row -> new Security(PostgresRows.objectName(row, "object"), row.getBoolean("relrowsecurity"),
            row.getBoolean("relforcerowsecurity"), new ArrayList<>()))) {
            security.put(each.table(), each);
        }
        for (PolicyRow policy : catalog.inSchemas(POLICIES, schemas, PostgresAccessLoader::policy)) {
            Security of = security.get(policy.table());
            if (of != null) {
                of.policies().add(policy.policy());
            }
        }
        Map<ObjectName, SequenceValue> values = sequenceValues(catalog, objects);

        List<DatabaseObject> result = new ArrayList<>(objects.size());
        for (DatabaseObject object : objects) {
            LoadEdges.Key key = LoadEdges.Key.of(Dialect.POSTGRESQL, object);
            Access of = access.get(key);
            List<Access.Privilege> columnPrivileges = columns.getOrDefault(key, List.of());
            if (of != null && !columnPrivileges.isEmpty()) {
                of = new Access(of.owner(), Stream.concat(of.privileges().stream(), columnPrivileges.stream()).toList(), of.defaultPrivileges());
            }
            result.add(with(object, of, security.get(object.name()), values, access));
        }
        return result;
    }

    private record ColumnPrivileges(LoadEdges.Key relation, List<Access.Privilege> privileges)
    {
    }

    private record Security(ObjectName table, boolean enabled, boolean forced, List<Table.Policy> policies)
    {
    }

    private record PolicyRow(ObjectName table, Table.Policy policy)
    {
    }

    private record SequenceValue(long lastValue, boolean called)
    {
    }

    private static PolicyRow policy(ResultSet row) throws SQLException
    {
        String command = switch (row.getString("polcmd")) {
            case "r" -> "SELECT";
            case "a" -> "INSERT";
            case "w" -> "UPDATE";
            case "d" -> "DELETE";
            default -> "ALL";
        };
        List<String> roles = new ArrayList<>();
        for (Object role : (Object[]) row.getArray("roles").getArray()) {
            roles.add(String.valueOf(role));
        }
        return new PolicyRow(PostgresRows.objectName(row, "object"), new Table.Policy(Objects.requireNonNull(PostgresRows.identifier(row, "polname")),
            row.getBoolean("polpermissive"), command, roles, row.getString("using_expression"), row.getString("check_expression"), List.of()));
    }

    /** The privileges of the arrays {@code <prefix>_grantors}, {@code _grantees}, {@code _privileges} and {@code _grantables}. */
    private static List<Access.Privilege> privileges(ResultSet row, String prefix, @Nullable Identifier column) throws SQLException
    {
        Object[] grantors = (Object[]) row.getArray(prefix + "_grantors").getArray();
        Object[] grantees = (Object[]) row.getArray(prefix + "_grantees").getArray();
        Object[] privileges = (Object[]) row.getArray(prefix + "_privileges").getArray();
        Object[] grantables = (Object[]) row.getArray(prefix + "_grantables").getArray();
        List<Access.Privilege> result = new ArrayList<>(privileges.length);
        for (int i = 0; i < privileges.length; i++) {
            result.add(new Access.Privilege(String.valueOf(grantors[i]), String.valueOf(grantees[i]), String.valueOf(privileges[i]), Boolean.TRUE.equals(grantables[i]), column));
        }
        return result;
    }

    /** The values of the sequences and the identity sequences of the objects that the connection's user may read, by their names. */
    private static Map<ObjectName, SequenceValue> sequenceValues(PostgresCatalog catalog, List<DatabaseObject> objects) throws SQLException
    {
        Map<String, ObjectName> names = new HashMap<>();
        for (DatabaseObject object : objects) {
            if (object instanceof Sequence sequence) {
                names.put(sequence.name().sql(), sequence.name());
            } else if (object instanceof Table table) {
                table.columns().stream().map(Column::identitySequence).filter(Objects::nonNull).forEach(identity -> names.put(identity.name().sql(), identity.name()));
            }
        }
        if (names.isEmpty()) {
            return Map.of();
        }
        List<String> readable = catalog.inSchemas(READABLE_SEQUENCES, List.copyOf(names.keySet()), row -> row.getString(1)).stream().sorted().toList();
        if (readable.isEmpty()) {
            return Map.of();
        }
        StringBuilder sql = new StringBuilder();
        for (int i = 0; i < readable.size(); i++) {
            sql.append(i == 0 ? "" : " UNION ALL ").append("SELECT ").append(i).append(" AS i, last_value, is_called FROM ").append(readable.get(i));
        }
        record ValueRow(int index, SequenceValue value)
        {
        }
        Map<ObjectName, SequenceValue> result = new HashMap<>();
        for (ValueRow row : catalog.all(sql.toString(), row -> new ValueRow(row.getInt("i"), new SequenceValue(row.getLong("last_value"), row.getBoolean("is_called"))))) {
            result.put(Objects.requireNonNull(names.get(readable.get(row.index()))), row.value());
        }
        return result;
    }

    /** The object with its access, and a table with its security and its identity sequences' values, a sequence with its value. */
    private static DatabaseObject with(DatabaseObject object, @Nullable Access access, @Nullable Security security, Map<ObjectName, SequenceValue> values,
        Map<LoadEdges.Key, Access> accessOf)
    {
        return switch (object) {
            case Schema schema -> new Schema(schema.name(), schema.comment(), schema.defaultCollation(), schema.dependency(), schema.dependsOn(), access, schema.defaultCharacterSet());
            case EnumType type -> new EnumType(type.name(), type.labels(), type.comment(), type.dependency(), type.dependsOn(), access);
            case CompositeType type -> new CompositeType(type.name(), type.attributes(), type.comment(), type.dependency(), type.dependsOn(), access);
            case RangeType range -> new RangeType(range.name(), range.subtype(), range.multirange(), range.multirangeSelected(), range.arrayType(), range.comment(),
                range.dependency(), range.dependsOn(), access);
            case Domain domain -> new Domain(domain.name(), domain.baseType(), domain.collation(), domain.notNull(), domain.checks(), domain.defaultValue(), domain.comment(),
                domain.dependency(), domain.dependsOn(), access);
            case Sequence sequence -> {
                SequenceValue value = values.get(sequence.name());
                yield new Sequence(sequence.name(), sequence.dataType(), sequence.start(), sequence.increment(), sequence.minValue(), sequence.maxValue(), sequence.cycle(),
                    sequence.serialColumnTables(), sequence.comment(), sequence.dependency(), sequence.dependsOn(), sequence.cache(), sequence.ownedBy(), access,
                    value == null ? null : value.lastValue(), value != null && value.called());
            }
            case Table table -> new Table(table.name(), table.type(), table.unlogged(), table.partition(), table.partitionBound(), table.partitionKey(), table.server(),
                table.columns().stream().map(column -> withValue(column, values, accessOf)).toList(), table.constraints(), table.indexes(), table.parents(), table.comment(),
                table.dependency(), table.dependsOn(), table.showCreate(), table.autoIncrement(), table.options(), table.ofType(), table.foreignOptions(), access,
                security != null && security.enabled(), security != null && security.forced(), security == null ? List.of() : security.policies());
            case View view -> new View(view.name(), view.materialized(), view.columns(), view.definition(), view.indexes(), view.comment(), view.dependency(),
                view.dependsOn(), view.showCreate(), view.definer(), view.options(), view.checkOption(), access);
            case Routine routine -> new Routine(routine.name(), routine.type(), routine.parameters(), routine.returnType(), routine.returnsSet(), routine.rowType(),
                routine.overload(), routine.argumentOrder(), routine.aggregate(), routine.definition(), routine.definitionArguments(), routine.definitionResult(),
                routine.sqlBody(), routine.comment(), routine.dependency(), routine.dependsOn(), routine.language(), routine.sqlMode(), access, routine.definer());
            case ForeignDataWrapper wrapper -> new ForeignDataWrapper(wrapper.name(), wrapper.handler(), wrapper.validator(), wrapper.options(), wrapper.comment(),
                wrapper.dependency(), wrapper.dependsOn(), access);
            case ForeignServer server -> new ForeignServer(server.name(), server.wrapper(), server.type(), server.version(), server.options(), server.comment(),
                server.dependency(), server.dependsOn(), access);
            default -> object;
        };
    }

    /** The column with the value and the access of its identity sequence. */
    private static Column withValue(Column column, Map<ObjectName, SequenceValue> values, Map<LoadEdges.Key, Access> accessOf)
    {
        Column.IdentitySequence identity = column.identitySequence();
        if (identity == null) {
            return column;
        }
        SequenceValue value = values.get(identity.name());
        Access access = accessOf.get(new LoadEdges.Key(ObjectKind.SEQUENCE, identity.name(), null, List.of()));
        return new Column(column.name(), column.type(), column.collation(), column.identity(), column.generation(), column.notNull(), column.defaultValue(),
            column.generationExpression(), column.comment(), new Column.IdentitySequence(identity.name(), identity.start(), identity.increment(), identity.minValue(),
            identity.maxValue(), identity.cache(), identity.cycle(), identity.dataType(), value == null ? null : value.lastValue(), value != null && value.called(), access),
            column.local(), column.notNullConstraint(), column.invisible(), column.autoIncrement(), column.onUpdate(), column.defaultExpression());
    }
}

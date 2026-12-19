package org.framefork.schema.dump.internal.mysql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DependencyLoadMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Event;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.Index;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.LoadWarning;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.Trigger;
import org.framefork.schema.dump.UnreadableDefinitionMode;
import org.framefork.schema.dump.UnreadableDefinitionsException;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.LoadEdges;
import org.framefork.schema.dump.internal.MissingSchemas;
import org.jspecify.annotations.Nullable;

/**
 * Loads a live MySQL 8.4+ schema into a {@link SchemaModel}, from {@code SHOW CREATE} and {@code information_schema}: the schemas with their default
 * collations, the tables, the views with their columns, the functions and procedures with their parameters, the triggers of the tables and the events.
 *
 * <p>The model holds each {@code SHOW CREATE} statement untouched, and next to it what the renderer may leave out of it or rewrite: the
 * {@code AUTO_INCREMENT} counter and the other options of a table, the definer of a view, routine, trigger and event, and the SQL mode and time zone the
 * statement was written in.
 *
 * <p>The connection needs to see the tables and views of the schemas: {@code SELECT} on them. {@code EXECUTE} on the schemas lets it see their routines;
 * the model has none, and the load does not fail, when the connection sees none. Without {@code SHOW VIEW}, the model holds a view without its
 * definition; without the global privilege {@code SHOW_ROUTINE}, it holds a routine without its definition, or fails as
 * {@link LoadOptions#unreadableDefinitions()} says. Without the {@code TRIGGER} privilege on a table, MySQL shows none of
 * its triggers, and without the {@code EVENT} privilege on a schema, none of its events: the loader sends a warning to {@link LoadOptions#warnings()} when it
 * cannot confirm them on the schema, and leaves out what MySQL does not show.
 *
 * <p>A view points to the tables and views its select reads and to the functions of its own schema it calls, a table to the tables its foreign keys
 * reference, and a trigger to its table. MySQL shows a user the tables and views of a view's select only in the schemas the user may read, so the edges of
 * a view to other schemas are missing for a user without the global {@code SELECT} privilege; the loader warns when it cannot confirm it. With
 * {@link LoadOptions#dependencies()} {@link DependencyLoadMode#LOAD}, the loader also reads what a view needs, as dependencies, with the schemas they are
 * in.
 *
 * <p>A table holds its columns, constraints and indexes as {@code information_schema} describes them. MySQL shows a generated invisible primary key in
 * {@code SHOW CREATE TABLE} and in every {@code information_schema} table only while {@code show_gipk_in_create_table_and_information_schema} is on, so
 * the model holds it in all of its facts or in none: {@link LoadOptions#generatedInvisiblePrimaryKeys()} says whether the loader leaves the session's
 * value alone or sets it while it loads. It uses {@code java.sql} only; the caller brings the JDBC driver.
 *
 * <p>Internal: {@link org.framefork.schema.dump.SchemaLoader} is the API.
 */
public final class MySqlLoader
{

    /** MySQL's error of a missing privilege on a table, such as {@code SHOW VIEW}. */
    private static final int TABLE_ACCESS_DENIED = 1142;

    /** MySQL's error of a missing privilege on a schema, such as {@code EVENT}. */
    private static final int DATABASE_ACCESS_DENIED = 1044;

    /** MySQL's error of a system variable that the server does not have. */
    private static final int UNKNOWN_SYSTEM_VARIABLE = 1193;

    /** The edges that a file follows to the objects it needs: a view's to what its select reads and calls. A foreign key loads without its table. */
    static final Set<Reference.Reason> DEPENDENCY_REASONS = EnumSet.of(Reference.Reason.RELATION_USAGE, Reference.Reason.ROUTINE_USAGE);

    private MySqlLoader()
    {
    }

    /**
     * Loads the model, with {@code show_gipk_in_create_table_and_information_schema} set for the session as the options say, and set back after, also when
     * the load fails. A server without the variable has no generated invisible primary keys, so the loader then sets nothing.
     */
    public static SchemaModel load(Connection connection, LoadOptions options) throws SQLException
    {
        if (!options.schemas().isEmpty()) {
            MissingSchemas.failOnMissing(options.schemas(), visibleSchemas(connection, options.schemas()));
        }
        String wanted = switch (options.generatedInvisiblePrimaryKeys()) {
            case SERVER -> null;
            case SHOW -> "1";
            case HIDE -> "0";
        };
        if (wanted == null) {
            return loadInSession(connection, options);
        }
        String previous = sessionVariable(connection, SHOW_GIPK);
        if (previous == null || previous.equals(wanted)) {
            return loadInSession(connection, options);
        }
        setShowGipk(connection, wanted);
        SchemaModel model;
        try {
            model = loadInSession(connection, options);
        } catch (Throwable e) {
            // Also for an Error, such as an AssertionError of a listener in a test.
            try {
                setShowGipk(connection, previous);
            } catch (SQLException restoreFailure) {
                e.addSuppressed(restoreFailure);
            }
            throw e;
        }
        setShowGipk(connection, previous);
        return model;
    }

    private static void setShowGipk(Connection connection, String value) throws SQLException
    {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET SESSION " + SHOW_GIPK + " = " + (value.equals("0") ? "OFF" : "ON"));
        }
    }

    private static final String SHOW_GIPK = "show_gipk_in_create_table_and_information_schema";

    /** The value of the session variable, or null when the server has no such variable. */
    private static @Nullable String sessionVariable(Connection connection, String name) throws SQLException
    {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT @@SESSION." + name)) {
            return rs.next() ? rs.getString(1) : null;
        } catch (SQLException e) {
            if (e.getErrorCode() != UNKNOWN_SYSTEM_VARIABLE) {
                throw e;
            }
            return null;
        }
    }

    private static SchemaModel loadInSession(Connection connection, LoadOptions options) throws SQLException
    {
        List<String> schemas = options.schemas().isEmpty() ? defaultSchemas(connection) : options.schemas();
        Set<ObjectKind> kinds = options.kinds();
        List<DatabaseObject> objects = new ArrayList<>();
        SessionGrants grants = new SessionGrants(connection);
        for (String schema : schemas) {
            // The routines take their schema's default collation, also without the kind.
            boolean withRoutines = kinds.contains(ObjectKind.FUNCTION) || kinds.contains(ObjectKind.PROCEDURE);
            Schema loaded = kinds.contains(ObjectKind.SCHEMA) || withRoutines ? schema(connection, schema, !kinds.contains(ObjectKind.SCHEMA)) : null;
            if (loaded != null) {
                objects.add(loaded);
            }
            Selector selects = (name, kind) -> options.selects(schema, name) && kinds.contains(kind);
            if (kinds.contains(ObjectKind.TABLE) || kinds.contains(ObjectKind.VIEW)) {
                objects.addAll(relations(connection, schema, selects, false));
            }
            if (withRoutines) {
                objects.addAll(routines(connection, schema, selects, false));
                warnUnlessRoutinesShown(options, grants, schema);
            }
            if (kinds.contains(ObjectKind.TRIGGER)) {
                objects.addAll(triggers(connection, grants, schema, options));
            }
            if (kinds.contains(ObjectKind.EVENT)) {
                objects.addAll(events(connection, grants, schema, options));
            }
        }
        // Without the global SELECT, a view's edges to other schemas are missing in every dependency mode, and the load order follows them.
        if (objects.stream().anyMatch(object -> object instanceof View view && view.definition() != null)) {
            warnUnlessPrivileged(options, grants, LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE, null, "SELECT", "MySQL does not show a user without it the tables"
                + " and views of other schemas that a view's select reads, so the model may lack the objects that the views need from them");
        }
        if (options.dependencies() == DependencyLoadMode.LOAD) {
            objects.addAll(dependencies(connection, objects, options));
        }
        if (options.unreadableDefinitions() == UnreadableDefinitionMode.FAIL) {
            failOnUnreadableDefinitions(objects.stream().filter(object -> !object.dependency()).toList());
        }
        return new SchemaModel(Dialect.MYSQL, schemas, objects, null);
    }

    /** Which objects of a schema to load, by name and kind. */
    @FunctionalInterface
    private interface Selector
    {
        boolean test(String name, ObjectKind kind);
    }

    /**
     * The objects that the loaded ones need along the edges that a file must follow, {@link #DEPENDENCY_REASONS}, and that are not loaded yet, each marked
     * as a dependency, with the schemas they are in; then the ones those need, and so on. An object that the user may not see is left out, with a warning,
     * and the reference to it stays.
     */
    private static List<DatabaseObject> dependencies(Connection connection, List<DatabaseObject> loaded, LoadOptions options) throws SQLException
    {
        Set<LoadEdges.Key> known = new HashSet<>();
        Set<String> schemas = new HashSet<>();
        for (DatabaseObject object : loaded) {
            known.add(LoadEdges.Key.of(Dialect.MYSQL, object));
            if (object instanceof Schema schema) {
                schemas.add(schema.name().name());
            }
        }
        List<DatabaseObject> result = new ArrayList<>();
        Deque<DatabaseObject> found = new ArrayDeque<>(loaded);
        while (!found.isEmpty()) {
            for (Reference reference : found.remove().dependsOn()) {
                LoadEdges.Key key = LoadEdges.Key.of(Dialect.MYSQL, reference);
                if (!DEPENDENCY_REASONS.contains(reference.reason()) || !known.add(key)) {
                    continue;
                }
                String schema = reference.name().schema();
                String name = reference.name().name();
                Selector only = (candidate, kind) -> candidate.equals(name) && kind == reference.kind();
                List<DatabaseObject> objects = new ArrayList<>(reference.kind() == ObjectKind.FUNCTION || reference.kind() == ObjectKind.PROCEDURE
                    ? routines(connection, schema, only, true) : relations(connection, schema, only, true));
                if (objects.isEmpty()) {
                    options.warnings().accept(new LoadWarning(LoadWarning.Kind.HIDDEN_DEPENDENCY, schema, reference.kind(), reference.name(), "The "
                        + reference.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " " + reference.name() + ", which a loaded object needs, does not exist or MySQL"
                        + " does not show it to this user, so the model leaves it out"));
                    continue;
                }
                if (schemas.add(schema)) {
                    Schema dependency = schema(connection, schema, true);
                    if (dependency != null) {
                        result.add(dependency);
                    }
                }
                result.addAll(objects);
                found.addAll(objects);
            }
        }
        return result;
    }

    /**
     * @throws UnreadableDefinitionsException when the user may not read the definition of an object, naming each with the privilege it lacks, in the order
     *     of their descriptions
     */
    private static void failOnUnreadableDefinitions(List<DatabaseObject> objects) throws SQLException
    {
        Map<String, UnreadableDefinitionsException.UnreadableDefinition> unreadable = new TreeMap<>();
        for (DatabaseObject object : objects) {
            if (object.definitionReadable()) {
                continue;
            }
            List<String> privileges = object instanceof View ? List.of("SHOW VIEW") : object instanceof Routine ? List.of("SHOW_ROUTINE") : List.of();
            String kind = object instanceof Routine routine ? (routine.type() == Routine.Type.PROCEDURE ? "procedure" : "function") : object.kind().name().toLowerCase(Locale.ROOT);
            String description = "the " + kind + " " + object.name() + (privileges.isEmpty() ? "" : " (" + String.join(", ", privileges) + ")");
            unreadable.put(description, new UnreadableDefinitionsException.UnreadableDefinition(object.name(), object.kind(), privileges));
        }
        if (!unreadable.isEmpty()) {
            throw new UnreadableDefinitionsException("MySQL does not show this user the definitions of " + String.join(", ", unreadable.keySet()) + ". Grant the user"
                + " the privileges in parentheses, leave the objects out with the excludes or the kinds, or load them as signatures with the unreadable definitions"
                + " mode signatures", List.copyOf(unreadable.values()));
        }
    }

    /** The connection's current database. */
    static List<String> defaultSchemas(Connection connection) throws SQLException
    {
        String catalog = connection.getCatalog();
        if (catalog == null || catalog.isEmpty()) {
            throw new SQLException("The connection has no current database to load; name the schemas in the load options");
        }
        return List.of(catalog);
    }

    /** The schemas of the list that {@code information_schema.SCHEMATA} shows the user, which leaves out the ones the user has no privilege in. */
    private static Set<String> visibleSchemas(Connection connection, List<String> schemas) throws SQLException
    {
        Set<String> result = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?")) {
            for (String schema : schemas) {
                statement.setString(1, schema);
                try (ResultSet rs = statement.executeQuery()) {
                    if (rs.next()) {
                        result.add(schema);
                    }
                }
            }
        }
        return result;
    }

    private static @Nullable Schema schema(Connection connection, String schema, boolean dependency) throws SQLException
    {
        try (PreparedStatement statement = connection.prepareStatement("SELECT DEFAULT_COLLATION_NAME, DEFAULT_CHARACTER_SET_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                String quoted = MySqlQuoting.quoteIdentifier(schema);
                return new Schema(new ObjectName(schema, schema, quoted, quoted), null, rs.getString(1), dependency, List.of(), null, rs.getString(2));
            }
        }
    }

    /**
     * The tables and views of the schema that the selector accepts, with their edges.
     *
     * @param dependency whether they are dependencies, see {@link DatabaseObject#dependency()}
     */
    private static List<DatabaseObject> relations(Connection connection, String schema, Selector selects, boolean dependency) throws SQLException
    {
        List<RelationRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT TABLE_NAME, TABLE_TYPE, TABLE_COMMENT, CREATE_OPTIONS FROM information_schema.TABLES WHERE TABLE_SCHEMA = ? AND TABLE_TYPE IN ('BASE TABLE', 'VIEW')")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "TABLE_NAME");
                    boolean view = "VIEW".equals(rs.getString(2));
                    if (selects.test(name, view ? ObjectKind.VIEW : ObjectKind.TABLE)) {
                        String createOptions = Objects.requireNonNullElse(rs.getString(4), "");
                        rows.add(new RelationRow(name(schema, name), view, emptyToNull(rs.getString(3)), List.of(createOptions.split(" ")).contains("partitioned")));
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            return List.of();
        }
        boolean withViews = rows.stream().anyMatch(RelationRow::view);
        Map<String, ViewRow> views = withViews ? views(connection, schema) : Map.of();
        Map<String, List<Reference>> edges = withViews ? viewEdges(connection, schema) : new HashMap<>();
        TableFacts facts = rows.stream().allMatch(RelationRow::view) ? new TableFacts(Map.of(), Map.of(), Map.of()) : tableFacts(connection, schema);
        foreignKeys(connection, schema).forEach((table, references) -> edges.merge(table, references, (first, second) -> Stream.concat(first.stream(), second.stream()).toList()));
        List<DatabaseObject> result = new ArrayList<>();
        for (RelationRow row : rows) {
            List<Reference> dependsOn = edges.getOrDefault(row.name().name(), List.of());
            if (row.view()) {
                result.add(view(connection, row.name(), views.get(row.name().name()), dependency, dependsOn));
                continue;
            }
            String showCreate;
            try {
                showCreate = showCreate(connection, "TABLE", row.name());
            } catch (SQLException e) {
                if (!dependency || e.getErrorCode() != TABLE_ACCESS_DENIED) {
                    throw e;
                }
                continue;
            }
            String name = row.name().name();
            result.add(table(row.name(), row.comment(), row.partitioned(), showCreate, dependency, dependsOn, facts.columns().getOrDefault(name, List.of()),
                facts.constraints().getOrDefault(name, List.of()), facts.indexes().getOrDefault(name, List.of())));
        }
        return result;
    }

    /**
     * A table or view as {@code information_schema.TABLES} describes it.
     *
     * @param partitioned whether its {@code CREATE_OPTIONS} say that it is partitioned
     */
    private record RelationRow(ObjectName name, boolean view, @Nullable String comment, boolean partitioned)
    {
    }

    /** The table of its {@code SHOW CREATE TABLE} statement, with the {@code AUTO_INCREMENT} counter apart from the other options. */
    static Table table(ObjectName name, @Nullable String comment, boolean partitioned, String showCreate)
    {
        return table(name, comment, partitioned, showCreate, false, List.of(), List.of(), List.of(), List.of());
    }

    /** As {@link #table(ObjectName, String, boolean, String)}, maybe a dependency and with edges. */
    private static Table table(ObjectName name, @Nullable String comment, boolean partitioned, String showCreate, boolean dependency, List<Reference> dependsOn,
        List<Column> columns, List<Table.Constraint> constraints, List<Index> indexes)
    {
        List<Table.Option> options = new ArrayList<>();
        Long autoIncrement = null;
        for (Table.Option option : MySqlTableOptions.of(showCreate)) {
            if (option.name().equals(MySqlTableOptions.AUTO_INCREMENT)) {
                // A bigint unsigned column counts beyond Long.MAX_VALUE.
                autoIncrement = Long.parseUnsignedLong(option.value());
            } else {
                options.add(option);
            }
        }
        return new Table(name, partitioned ? Table.Type.PARTITIONED : Table.Type.ORDINARY, false, false, null, null, null, columns, constraints, indexes, List.of(), comment,
            dependency, dependsOn, showCreate, autoIncrement, options, null, List.of(), null, false, false, List.of());
    }

    /**
     * The columns, constraints and indexes of the tables of a schema, each by table, as {@code information_schema} describes them.
     *
     * @param columns the columns, in their order
     * @param constraints the primary key, unique constraints, foreign keys and checks, in that order and then by name
     * @param indexes the indexes, the primary key's first, then by name
     */
    private record TableFacts(Map<String, List<Column>> columns, Map<String, List<Table.Constraint>> constraints, Map<String, List<Index>> indexes)
    {
    }

    /** What MySQL's {@code EXTRA} column says of a column's {@code ON UPDATE}. */
    private static final Pattern ON_UPDATE = Pattern.compile("(?i)\\bon update (\\S+)");

    /** The facts of the schema's tables, which MySQL shows only for the tables that the user may see. */
    private static TableFacts tableFacts(Connection connection, String schema) throws SQLException
    {
        Map<String, List<Column>> columns = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT c.TABLE_NAME, c.COLUMN_NAME, c.COLUMN_TYPE, c.DATA_TYPE, c.IS_NULLABLE, c.COLUMN_DEFAULT, c.EXTRA, c.CHARACTER_SET_NAME, c.COLLATION_NAME,
                c.GENERATION_EXPRESSION, c.COLUMN_COMMENT
            FROM information_schema.COLUMNS c
            JOIN information_schema.TABLES t ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME AND t.TABLE_TYPE = 'BASE TABLE'
            WHERE c.TABLE_SCHEMA = ?
            ORDER BY c.TABLE_NAME, c.ORDINAL_POSITION
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(2), "COLUMN_NAME");
                    String extra = Objects.requireNonNullElse(rs.getString(7), "");
                    String lowerExtra = extra.toLowerCase(Locale.ROOT);
                    String generationExpression = emptyToNull(rs.getString(10));
                    generationExpression = generationExpression == null ? null : unescape(generationExpression);
                    String defaultValue = rs.getString(6);
                    if (defaultValue != null && lowerExtra.contains("default_generated")) {
                        defaultValue = unescape(defaultValue);
                    }
                    Column.Generation generation = generationExpression == null ? Column.Generation.NONE
                        : lowerExtra.contains("stored generated") ? Column.Generation.STORED : Column.Generation.VIRTUAL;
                    Matcher onUpdate = ON_UPDATE.matcher(extra);
                    DataType type = dataType(requireValue(rs.getString(3), "COLUMN_TYPE"), requireValue(rs.getString(4), "DATA_TYPE"), rs.getString(8), rs.getString(9));
                    columns.computeIfAbsent(requireValue(rs.getString(1), "TABLE_NAME"), ignored -> new ArrayList<>()).add(new Column(
                        new Identifier(name, MySqlQuoting.quoteIdentifier(name)), type, null, Column.Identity.NONE, generation, !"YES".equals(rs.getString(5)),
                        generation == Column.Generation.NONE ? defaultValue : null, generationExpression, emptyToNull(rs.getString(11)), null, true, null,
                        lowerExtra.contains("invisible"), lowerExtra.contains("auto_increment"), onUpdate.find() ? onUpdate.group(1) : null,
                        lowerExtra.contains("default_generated")));
                }
            }
        }

        Map<List<String>, List<String[]>> keyColumns = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT TABLE_NAME, CONSTRAINT_NAME, COLUMN_NAME, REFERENCED_COLUMN_NAME
            FROM information_schema.KEY_COLUMN_USAGE
            WHERE TABLE_SCHEMA = ?
            ORDER BY TABLE_NAME, CONSTRAINT_NAME, ORDINAL_POSITION
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    // A unique key and a foreign key may share a name: only the foreign key's columns reference another.
                    String referenced = rs.getString(4);
                    keyColumns.computeIfAbsent(List.of(requireValue(rs.getString(1), "TABLE_NAME"), requireValue(rs.getString(2), "CONSTRAINT_NAME"), String.valueOf(referenced != null)),
                        ignored -> new ArrayList<>()).add(new String[] {requireValue(rs.getString(3), "COLUMN_NAME"), referenced});
                }
            }
        }
        Map<String, List<Table.Constraint>> constraints = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT tc.TABLE_NAME, tc.CONSTRAINT_NAME, tc.CONSTRAINT_TYPE, tc.ENFORCED, cc.CHECK_CLAUSE, rc.UNIQUE_CONSTRAINT_SCHEMA, rc.REFERENCED_TABLE_NAME,
                rc.UNIQUE_CONSTRAINT_NAME, rc.UPDATE_RULE, rc.DELETE_RULE
            FROM information_schema.TABLE_CONSTRAINTS tc
            LEFT JOIN information_schema.CHECK_CONSTRAINTS cc ON tc.CONSTRAINT_TYPE = 'CHECK' AND cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA
                AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
            LEFT JOIN information_schema.REFERENTIAL_CONSTRAINTS rc ON tc.CONSTRAINT_TYPE = 'FOREIGN KEY' AND rc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA
                AND rc.TABLE_NAME = tc.TABLE_NAME AND rc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
            WHERE tc.TABLE_SCHEMA = ?
            ORDER BY tc.TABLE_NAME, FIELD(tc.CONSTRAINT_TYPE, 'PRIMARY KEY', 'UNIQUE', 'FOREIGN KEY', 'CHECK'), tc.CONSTRAINT_NAME
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String table = requireValue(rs.getString(1), "TABLE_NAME");
                    String name = requireValue(rs.getString(2), "CONSTRAINT_NAME");
                    String type = requireValue(rs.getString(3), "CONSTRAINT_TYPE");
                    List<String[]> parts = keyColumns.getOrDefault(List.of(table, name, String.valueOf(type.equals("FOREIGN KEY"))), List.of());
                    List<Identifier> own = parts.stream().map(part -> identifier(part[0])).toList();
                    String ownList = own.stream().map(Identifier::sql).collect(Collectors.joining(",", "(", ")"));
                    Identifier constraintName = identifier(name);
                    Table.Constraint constraint = switch (type) {
                        case "PRIMARY KEY" -> new Table.Constraint(constraintName, Table.ConstraintType.PRIMARY_KEY, "PRIMARY KEY " + ownList, null, null, constraintName, 0,
                            false, true, true, false, List.of(), own, List.of());
                        case "UNIQUE" -> new Table.Constraint(constraintName, Table.ConstraintType.UNIQUE, "UNIQUE " + ownList, null, null, constraintName, 0, false, true,
                            true, false, List.of(), own, List.of());
                        case "FOREIGN KEY" -> {
                            ObjectName referenced = name(requireValue(rs.getString(6), "UNIQUE_CONSTRAINT_SCHEMA"), requireValue(rs.getString(7), "REFERENCED_TABLE_NAME"));
                            List<Identifier> referencedColumns = new ArrayList<>();
                            for (String[] part : parts) {
                                referencedColumns.add(identifier(requireValue(part[1], "REFERENCED_COLUMN_NAME")));
                            }
                            // SHOW CREATE TABLE separates the columns of a foreign key with a space too, those of a key without.
                            StringBuilder definition = new StringBuilder("FOREIGN KEY ").append(own.stream().map(Identifier::sql).collect(Collectors.joining(", ", "(", ")")))
                                .append(" REFERENCES ").append(referenced.sql()).append(' ')
                                .append(referencedColumns.stream().map(Identifier::sql).collect(Collectors.joining(", ", "(", ")")));
                            for (String[] rule : new String[][] {{"DELETE", rs.getString(10)}, {"UPDATE", rs.getString(9)}}) {
                                if (rule[1] != null && !rule[1].equals("NO ACTION")) {
                                    definition.append(" ON ").append(rule[0]).append(' ').append(rule[1]);
                                }
                            }
                            String uniqueName = rs.getString(8);
                            yield new Table.Constraint(constraintName, Table.ConstraintType.FOREIGN_KEY, definition.toString(), referenced, referenced.sql(),
                                uniqueName == null ? null : identifier(uniqueName), 0, false, true, true, false,
                                List.of(new Reference(ObjectKind.TABLE, referenced, List.of(), Reference.Reason.FOREIGN_KEY)), own, referencedColumns);
                        }
                        default -> new Table.Constraint(constraintName, Table.ConstraintType.CHECK, "CHECK (" + unescape(Objects.requireNonNullElse(rs.getString(5), "")) + ")"
                            + ("NO".equals(rs.getString(4)) ? " NOT ENFORCED" : ""), null, null, null, 0, false, true, true, false, List.of(), List.of(), List.of());
                    };
                    constraints.computeIfAbsent(table, ignored -> new ArrayList<>()).add(constraint);
                }
            }
        }

        Map<List<String>, IndexRow> indexRows = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT TABLE_NAME, INDEX_NAME, NON_UNIQUE, COLUMN_NAME, SUB_PART, COLLATION, INDEX_TYPE, EXPRESSION, IS_VISIBLE, INDEX_COMMENT
            FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = ?
            ORDER BY TABLE_NAME, INDEX_NAME <> 'PRIMARY', INDEX_NAME, SEQ_IN_INDEX
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String table = requireValue(rs.getString(1), "TABLE_NAME");
                    String name = requireValue(rs.getString(2), "INDEX_NAME");
                    IndexRow row = indexRows.computeIfAbsent(List.of(table, name), ignored -> new IndexRow(table, name, new ArrayList<>()));
                    String method = requireValue(rs.getString(7), "INDEX_TYPE");
                    String expression = rs.getString(8);
                    // MySQL reports a prefix of 32 for every part of a spatial index, which it neither has nor prints.
                    Integer prefix = rs.getObject(5) == null || method.equals("SPATIAL") ? null : rs.getInt(5);
                    row.parts().add(new IndexPartRow(rs.getInt(3) == 0, rs.getString(4), prefix, "D".equals(rs.getString(6)), method,
                        expression == null ? null : unescape(expression), !"NO".equals(rs.getString(9)), emptyToNull(rs.getString(10))));
                }
            }
        }
        Map<String, List<Index>> indexes = new HashMap<>();
        for (IndexRow row : indexRows.values()) {
            IndexPartRow first = row.parts().getFirst();
            List<Index.Part> parts = row.parts().stream().map(part -> new Index.Part(part.column() == null ? null : identifier(part.column()), part.expression(),
                part.prefix(), part.descending())).toList();
            String partList = parts.stream().map(part -> (part.column() == null ? "(" + part.expression() + ")" : Objects.requireNonNull(part.column()).sql()
                + (part.prefix() == null ? "" : "(" + part.prefix() + ")")) + (part.descending() ? " DESC" : "")).collect(Collectors.joining(",", "(", ")"));
            String keyword = row.name().equals("PRIMARY") ? "PRIMARY KEY " : (first.unique() ? "UNIQUE KEY " : first.method().equals("FULLTEXT") ? "FULLTEXT KEY "
                : first.method().equals("SPATIAL") ? "SPATIAL KEY " : "KEY ") + MySqlQuoting.quoteIdentifier(row.name()) + " ";
            indexes.computeIfAbsent(row.table(), ignored -> new ArrayList<>()).add(new Index(identifier(row.name()), keyword + partList, List.of(), null, parts, first.unique(),
                first.method(), first.visible(), first.comment()));
        }
        return new TableFacts(columns, constraints, indexes);
    }

    /** The rows of {@code information_schema.STATISTICS} of one index. */
    private record IndexRow(String table, String name, List<IndexPartRow> parts)
    {
    }

    /** One row of {@code information_schema.STATISTICS}, which repeats the facts of its index in every part. */
    private record IndexPartRow(boolean unique, @Nullable String column, @Nullable Integer prefix, boolean descending, String method, @Nullable String expression,
        boolean visible, @Nullable String comment)
    {
    }

    /**
     * An expression as {@code SHOW CREATE TABLE} prints it, from the text {@code information_schema} keeps of a check, an expression default, a generated
     * column or a functional index part, which escapes each quote and backslash with a backslash.
     */
    static String unescape(String text)
    {
        StringBuilder result = new StringBuilder(text.length());
        for (int at = 0; at < text.length(); at++) {
            char ch = text.charAt(at);
            if (ch == '\\' && at + 1 < text.length()) {
                at++;
                ch = text.charAt(at);
            }
            result.append(ch);
        }
        return result.toString();
    }

    private static Identifier identifier(String name)
    {
        return new Identifier(name, MySqlQuoting.quoteIdentifier(name));
    }

    /** What {@code information_schema.VIEWS} says of a view. Its definition is empty when the connection may not see it. */
    private record ViewRow(String definition, @Nullable String definer, View.@Nullable CheckOption checkOption)
    {
    }

    /**
     * The edges of the schema's views, by view: to the tables and views their selects read, from {@code VIEW_TABLE_USAGE}, and to the functions they
     * call, from {@code VIEW_ROUTINE_USAGE}, which leaves out a function of another schema. MySQL shows them only for the views whose definition the user
     * may see. The objects of MySQL's own schemas are built in, so no edge points to them.
     */
    private static Map<String, List<Reference>> viewEdges(Connection connection, String schema) throws SQLException
    {
        Map<String, List<Reference>> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT u.VIEW_NAME, u.TABLE_SCHEMA, u.TABLE_NAME, t.TABLE_TYPE
            FROM information_schema.VIEW_TABLE_USAGE u
            LEFT JOIN information_schema.TABLES t ON t.TABLE_SCHEMA = u.TABLE_SCHEMA AND t.TABLE_NAME = u.TABLE_NAME
            WHERE u.VIEW_SCHEMA = ? AND u.TABLE_SCHEMA NOT IN ('mysql', 'sys', 'information_schema', 'performance_schema')
            ORDER BY u.VIEW_NAME, u.TABLE_SCHEMA, u.TABLE_NAME
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ObjectKind kind = "VIEW".equals(rs.getString(4)) ? ObjectKind.VIEW : ObjectKind.TABLE;
                    result.computeIfAbsent(requireValue(rs.getString(1), "VIEW_NAME"), ignored -> new ArrayList<>()).add(new Reference(kind,
                        name(requireValue(rs.getString(2), "TABLE_SCHEMA"), requireValue(rs.getString(3), "TABLE_NAME")), List.of(), Reference.Reason.RELATION_USAGE));
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT TABLE_NAME, SPECIFIC_SCHEMA, SPECIFIC_NAME
            FROM information_schema.VIEW_ROUTINE_USAGE
            WHERE TABLE_SCHEMA = ? AND SPECIFIC_SCHEMA NOT IN ('mysql', 'sys', 'information_schema', 'performance_schema')
            ORDER BY TABLE_NAME, SPECIFIC_SCHEMA, SPECIFIC_NAME
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.computeIfAbsent(requireValue(rs.getString(1), "TABLE_NAME"), ignored -> new ArrayList<>()).add(new Reference(ObjectKind.FUNCTION,
                        name(requireValue(rs.getString(2), "SPECIFIC_SCHEMA"), requireValue(rs.getString(3), "SPECIFIC_NAME")), List.of(), Reference.Reason.ROUTINE_USAGE));
                }
            }
        }
        return result;
    }

    /** The edges of the schema's tables to the tables their foreign keys reference, by table, from {@code REFERENTIAL_CONSTRAINTS}. */
    private static Map<String, List<Reference>> foreignKeys(Connection connection, String schema) throws SQLException
    {
        Map<String, List<Reference>> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT DISTINCT TABLE_NAME, UNIQUE_CONSTRAINT_SCHEMA, REFERENCED_TABLE_NAME
            FROM information_schema.REFERENTIAL_CONSTRAINTS
            WHERE CONSTRAINT_SCHEMA = ? AND NOT (UNIQUE_CONSTRAINT_SCHEMA = CONSTRAINT_SCHEMA AND REFERENCED_TABLE_NAME = TABLE_NAME)
            ORDER BY TABLE_NAME, UNIQUE_CONSTRAINT_SCHEMA, REFERENCED_TABLE_NAME
            """)) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.computeIfAbsent(requireValue(rs.getString(1), "TABLE_NAME"), ignored -> new ArrayList<>()).add(new Reference(ObjectKind.TABLE,
                        name(requireValue(rs.getString(2), "UNIQUE_CONSTRAINT_SCHEMA"), requireValue(rs.getString(3), "REFERENCED_TABLE_NAME")), List.of(),
                        Reference.Reason.FOREIGN_KEY));
                }
            }
        }
        return result;
    }

    /** The views of the schema, by name. */
    private static Map<String, ViewRow> views(Connection connection, String schema) throws SQLException
    {
        Map<String, ViewRow> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT TABLE_NAME, VIEW_DEFINITION, DEFINER, CHECK_OPTION FROM information_schema.VIEWS WHERE TABLE_SCHEMA = ?")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    View.CheckOption checkOption = switch (Objects.requireNonNullElse(rs.getString(4), "NONE")) {
                        case "LOCAL" -> View.CheckOption.LOCAL;
                        case "CASCADED" -> View.CheckOption.CASCADED;
                        default -> null;
                    };
                    result.put(requireValue(rs.getString(1), "TABLE_NAME"), new ViewRow(Objects.requireNonNullElse(rs.getString(2), ""), rs.getString(3), checkOption));
                }
            }
        }
        return result;
    }

    /** A view, without its definition when the connection may not see it. MySQL then shows an empty one, and refuses {@code SHOW CREATE VIEW}. */
    private static View view(Connection connection, ObjectName name, @Nullable ViewRow row, boolean dependency, List<Reference> dependsOn) throws SQLException
    {
        String definition = row == null || row.definition().isEmpty() ? null : row.definition();
        String showCreate = null;
        if (definition != null) {
            try {
                showCreate = showCreate(connection, "VIEW", name);
            } catch (SQLException e) {
                if (e.getErrorCode() != TABLE_ACCESS_DENIED) {
                    throw e;
                }
                definition = null;
            }
        }
        return new View(name, false, viewColumns(connection, name), definition, List.of(), null, dependency, dependsOn, showCreate, row == null ? null : row.definer(), List.of(),
            row == null ? null : row.checkOption(), null);
    }

    /** The columns of the view, in its column order, with the types MySQL derived for them. Empty when MySQL cannot resolve the view's select. */
    private static List<Column> viewColumns(Connection connection, ObjectName view) throws SQLException
    {
        List<Column> columns = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT COLUMN_NAME, COLUMN_TYPE, DATA_TYPE, IS_NULLABLE, COLUMN_DEFAULT, COLUMN_COMMENT, CHARACTER_SET_NAME, COLLATION_NAME"
                + " FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? ORDER BY ORDINAL_POSITION")) {
            statement.setString(1, view.schema());
            statement.setString(2, view.name());
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "COLUMN_NAME");
                    DataType type = dataType(requireValue(rs.getString(2), "COLUMN_TYPE"), requireValue(rs.getString(3), "DATA_TYPE"), rs.getString(7), rs.getString(8));
                    columns.add(new Column(new Identifier(name, MySqlQuoting.quoteIdentifier(name)), type, null, Column.Identity.NONE, Column.Generation.NONE,
                        !"YES".equals(rs.getString(4)), rs.getString(5), null, emptyToNull(rs.getString(6)), null, true, null, false, false, null, false));
                }
            }
        }
        return columns;
    }

    /**
     * The functions and procedures of the schema that the selector accepts.
     *
     * @param dependency whether they are dependencies, see {@link DatabaseObject#dependency()}
     */
    private static List<Routine> routines(Connection connection, String schema, Selector selects, boolean dependency) throws SQLException
    {
        List<RoutineRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT ROUTINE_NAME, ROUTINE_TYPE, DTD_IDENTIFIER, DATA_TYPE, CHARACTER_SET_NAME, COLLATION_NAME, ROUTINE_COMMENT, EXTERNAL_LANGUAGE, DEFINER"
                + " FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = ? AND ROUTINE_TYPE IN ('FUNCTION', 'PROCEDURE')")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "ROUTINE_NAME");
                    boolean function = "FUNCTION".equals(rs.getString(2));
                    if (!selects.test(name, function ? ObjectKind.FUNCTION : ObjectKind.PROCEDURE)) {
                        continue;
                    }
                    DataType returnType = function ? dataType(requireValue(rs.getString(3), "DTD_IDENTIFIER"), requireValue(rs.getString(4), "DATA_TYPE"), rs.getString(5), rs.getString(6))
                        : null;
                    rows.add(new RoutineRow(name(schema, name), function ? Routine.Type.FUNCTION : Routine.Type.PROCEDURE, returnType, emptyToNull(rs.getString(7)),
                        Objects.requireNonNullElse(rs.getString(8), "SQL"), rs.getString(9)));
                }
            }
        }
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<List<String>, List<Routine.Parameter>> parameters = parameters(connection, schema);
        List<Routine> result = new ArrayList<>();
        for (RoutineRow row : rows) {
            Definition definition = definition(connection, row);
            result.add(new Routine(row.name(), row.type(), parameters.getOrDefault(List.of(row.type().name(), row.name().name()), List.of()), row.returnType(), false, null, null,
                0, null, definition.statement(), null, null, null, row.comment(), dependency, List.of(), row.language(), definition.statement() == null ? null : definition.sqlMode(), null,
                row.definer()));
        }
        return result;
    }

    /** A routine as {@code information_schema.ROUTINES} describes it; {@code returnType} is null for a procedure. */
    private record RoutineRow(ObjectName name, Routine.Type type, @Nullable DataType returnType, @Nullable String comment, String language, @Nullable String definer)
    {
    }

    /** The parameters of the schema's routines in order, by routine type and name. */
    private static Map<List<String>, List<Routine.Parameter>> parameters(Connection connection, String schema) throws SQLException
    {
        Map<List<String>, List<Routine.Parameter>> result = new HashMap<>();
        // Position 0 is a function's return value.
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT SPECIFIC_NAME, ROUTINE_TYPE, PARAMETER_MODE, PARAMETER_NAME, DTD_IDENTIFIER, DATA_TYPE, CHARACTER_SET_NAME, COLLATION_NAME"
                + " FROM information_schema.PARAMETERS WHERE SPECIFIC_SCHEMA = ? AND ORDINAL_POSITION > 0 ORDER BY SPECIFIC_NAME, ROUTINE_TYPE, ORDINAL_POSITION")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(4), "PARAMETER_NAME");
                    Routine.Mode mode = switch (Objects.requireNonNullElse(rs.getString(3), "IN")) {
                        case "OUT" -> Routine.Mode.OUT;
                        case "INOUT" -> Routine.Mode.INOUT;
                        default -> Routine.Mode.IN;
                    };
                    DataType type = dataType(requireValue(rs.getString(5), "DTD_IDENTIFIER"), requireValue(rs.getString(6), "DATA_TYPE"), rs.getString(7), rs.getString(8));
                    result.computeIfAbsent(List.of(requireValue(rs.getString(2), "ROUTINE_TYPE"), requireValue(rs.getString(1), "SPECIFIC_NAME")), key -> new ArrayList<>())
                        .add(new Routine.Parameter(new Identifier(name, MySqlQuoting.quoteIdentifier(name)), mode, type, null));
                }
            }
        }
        return result;
    }

    /**
     * What {@code SHOW CREATE} prints of a routine.
     *
     * @param sqlMode the SQL mode the routine was created in
     * @param statement the routine's statement, which MySQL shows as null to a user without the {@code SHOW_ROUTINE} privilege who did not create the routine
     */
    private record Definition(String sqlMode, @Nullable String statement)
    {
    }

    private static Definition definition(Connection connection, RoutineRow routine) throws SQLException
    {
        String type = routine.type() == Routine.Type.FUNCTION ? "FUNCTION" : "PROCEDURE";
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SHOW CREATE " + type + " " + routine.name().sql())) {
            if (!rs.next()) {
                throw new SQLException("SHOW CREATE " + type + " returned nothing for " + routine.name());
            }
            return new Definition(Objects.requireNonNullElse(rs.getString(2), ""), rs.getString(3));
        }
    }

    /**
     * The triggers of the schema's tables that the options select, in the order in which they fire on each table, timing and event. MySQL shows a user only
     * the triggers of the tables on which it has the {@code TRIGGER} privilege, and says nothing of the others; the loader warns when {@code SHOW GRANTS}
     * does not confirm the privilege on the schema, and says how many triggers MySQL showed.
     */
    private static List<Trigger> triggers(Connection connection, SessionGrants grants, String schema, LoadOptions options) throws SQLException
    {
        List<TriggerRow> rows = new ArrayList<>();
        int visible = 0;
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT TRIGGER_NAME, EVENT_OBJECT_TABLE, ACTION_TIMING, EVENT_MANIPULATION, ACTION_ORDER, DEFINER FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = ?"
                + " ORDER BY EVENT_OBJECT_TABLE, ACTION_TIMING, EVENT_MANIPULATION, ACTION_ORDER")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    visible++;
                    String table = requireValue(rs.getString(2), "EVENT_OBJECT_TABLE");
                    if (options.selects(schema, table)) {
                        rows.add(new TriggerRow(name(schema, requireValue(rs.getString(1), "TRIGGER_NAME")), name(schema, table), new Trigger.Action(
                            requireValue(rs.getString(3), "ACTION_TIMING"), requireValue(rs.getString(4), "EVENT_MANIPULATION"), rs.getInt(5)),
                            requireValue(rs.getString(6), "DEFINER")));
                    }
                }
            }
        }
        // The count is of the whole schema, before the includes and excludes, as it tells which of the schema's tables the user has the privilege on.
        warnUnlessPrivileged(options, grants, LoadWarning.Kind.MISSING_TRIGGER_PRIVILEGE, schema, "TRIGGER", "MySQL shows a user only the triggers of the tables on"
            + " which it has the privilege, and says nothing of the others. MySQL showed this user " + visible + (visible == 1 ? " trigger" : " triggers") + " in the whole schema, so the model may lack some");
        List<Trigger> result = new ArrayList<>();
        for (TriggerRow row : rows) {
            Definition definition;
            try {
                definition = showCreate(connection, "TRIGGER", row.name(), 3);
            } catch (SQLException e) {
                if (e.getErrorCode() != TABLE_ACCESS_DENIED) {
                    throw e;
                }
                options.warnings().accept(new LoadWarning(LoadWarning.Kind.HIDDEN_TRIGGER, schema, ObjectKind.TRIGGER, row.name(), "MySQL does not show this user the trigger " + row.name()
                    + ", so the model leaves it out. Grant the user the TRIGGER privilege on its table " + row.table()));
                continue;
            }
            result.add(new Trigger(row.name(), row.table(), Objects.requireNonNull(definition.statement(), "a trigger's statement"), Trigger.FiringState.ENABLED, false, null,
                false, List.of(new Reference(ObjectKind.TABLE, row.table(), List.of(), Reference.Reason.TRIGGER_TABLE)), null, row.action(), row.definer(),
                definition.sqlMode()));
        }
        return result;
    }

    /** A trigger as {@code information_schema.TRIGGERS} describes it. */
    private record TriggerRow(ObjectName name, ObjectName table, Trigger.Action action, String definer)
    {
    }

    /**
     * The events of the schema that the options select. MySQL shows a user only the events of the schemas on which it has the {@code EVENT} privilege, and
     * says nothing of the others; the loader warns when it cannot confirm the privilege.
     */
    private static List<Event> events(Connection connection, SessionGrants grants, String schema, LoadOptions options) throws SQLException
    {
        List<EventRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT EVENT_NAME, DEFINER, EVENT_COMMENT FROM information_schema.EVENTS WHERE EVENT_SCHEMA = ?")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "EVENT_NAME");
                    if (options.selects(schema, name)) {
                        rows.add(new EventRow(name(schema, name), requireValue(rs.getString(2), "DEFINER"), emptyToNull(rs.getString(3))));
                    }
                }
            }
        }
        warnUnlessPrivileged(options, grants, LoadWarning.Kind.MISSING_EVENT_PRIVILEGE, schema, "EVENT", "MySQL does not show a user without it the schema's events, so the model may lack some of them");
        List<Event> result = new ArrayList<>();
        for (EventRow row : rows) {
            ObjectName name = row.name();
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SHOW CREATE EVENT " + name.sql())) {
                if (!rs.next()) {
                    throw new SQLException("SHOW CREATE EVENT returned nothing for " + name);
                }
                result.add(new Event(name, requireValue(rs.getString(4), "SHOW CREATE EVENT of " + name), row.definer(), Objects.requireNonNullElse(rs.getString(2), ""),
                    requireValue(rs.getString(3), "time_zone of " + name), row.comment(), false, List.of()));
            } catch (SQLException e) {
                if (e.getErrorCode() != DATABASE_ACCESS_DENIED) {
                    throw e;
                }
                options.warnings().accept(new LoadWarning(LoadWarning.Kind.HIDDEN_EVENT, schema, ObjectKind.EVENT, name, "MySQL does not show this user the event " + name
                    + ", so the model leaves it out. Grant the user the EVENT privilege on the schema " + schema));
            }
        }
        return result;
    }

    /** An event as {@code information_schema.EVENTS} describes it. */
    private record EventRow(ObjectName name, String definer, @Nullable String comment)
    {
    }

    /**
     * Warns when {@code SHOW GRANTS} lists no grant of the privilege to the user on the whole schema, at the global or the schema level, by a schema
     * pattern or from a role that is active in the session, without which MySQL silently shows the user fewer of the schema's objects. A grant on single
     * tables does not count.
     *
     * @param kind the kind of the warning
     * @param schema the schema, or null for the global privilege alone, which a partial revoke on any schema takes away
     * @param consequence what MySQL does without the privilege, and what the model may lack, as a sentence without its full stop
     */
    private static void warnUnlessPrivileged(LoadOptions options, SessionGrants grants, LoadWarning.Kind kind, @Nullable String schema, String privilege, String consequence)
        throws SQLException
    {
        MySqlGrants granted = grants.get();
        if (schema == null ? granted.hasGlobalEverywhere(privilege) : granted.hasOn(privilege, schema)) {
            return;
        }
        if (schema == null) {
            String listed = granted.hasGlobal(privilege) ? "SHOW GRANTS lists the global " + privilege + " privilege for this user, but also a partial revoke of it on"
                + " some schemas or a REVOKE line that the loader cannot read" : "SHOW GRANTS lists no global " + privilege + " privilege for this user, neither directly nor from"
                + " an active role";
            options.warnings().accept(new LoadWarning(kind, null, null, null, listed + ". " + consequence + ". Grant the user the privilege on every schema"));
            return;
        }
        options.warnings().accept(new LoadWarning(kind, schema, null, null, "SHOW GRANTS lists no " + privilege + " privilege on the schema " + schema + " for this user, globally, on a"
            + " matching schema pattern or from an active role. " + consequence + ". Grant the user the privilege on the schema"));
    }

    /**
     * Warns when {@code SHOW GRANTS} lists none of the privileges that show the user every routine of the schema: {@code EXECUTE}, {@code CREATE ROUTINE}
     * or {@code ALTER ROUTINE} on the schema or globally, or the global {@code SHOW_ROUTINE} or {@code SELECT}. MySQL shows a user without them only the
     * routines it defined or holds a grant on, and says nothing of the others. A grant on single routines does not count, so the warning may come though
     * MySQL shows every routine. A partial revoke of {@code SELECT} on the schema takes the global one away, and a grant of {@code SELECT} on the schema
     * shows no routines; {@code SHOW_ROUTINE} is a dynamic privilege, which no partial revoke takes from one schema.
     */
    private static void warnUnlessRoutinesShown(LoadOptions options, SessionGrants grants, String schema) throws SQLException
    {
        MySqlGrants granted = grants.get();
        if (Stream.of("EXECUTE", "CREATE ROUTINE", "ALTER ROUTINE").anyMatch(privilege -> granted.hasOn(privilege, schema))
            || granted.hasGlobal("SHOW_ROUTINE") || granted.hasGlobalOn("SELECT", schema)) {
            return;
        }
        options.warnings().accept(new LoadWarning(LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE, schema, null, null, "SHOW GRANTS lists no EXECUTE, CREATE ROUTINE or ALTER"
            + " ROUTINE privilege on the schema " + schema + " for this user, globally, on a matching schema pattern or from an active role, nor the global SHOW_ROUTINE"
            + " privilege, nor a global SELECT privilege that no partial revoke takes from the schema."
            + " MySQL shows a user without them only the routines it defined or holds a grant on, and says nothing of the others, so the model may lack some of the"
            + " schema's functions and procedures. Grant the user the EXECUTE privilege on the schema"));
    }

    /** The grants of the current user, with those of its active roles, read once per load when a check first needs them. A user may always list its own grants. */
    private static final class SessionGrants
    {

        private final Connection connection;

        private @Nullable MySqlGrants grants;

        SessionGrants(Connection connection)
        {
            this.connection = connection;
        }

        MySqlGrants get() throws SQLException
        {
            MySqlGrants read = grants;
            if (read != null) {
                return read;
            }
            List<String> statements = new ArrayList<>();
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SHOW GRANTS")) {
                while (rs.next()) {
                    statements.add(Objects.requireNonNullElse(rs.getString(1), ""));
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT @@GLOBAL.partial_revokes")) {
                read = MySqlGrants.parse(statements, rs.next() && rs.getBoolean(1));
            }
            grants = read;
            return read;
        }
    }

    private static DataType dataType(String sql, String dataType, @Nullable String characterSet, @Nullable String collation)
    {
        return new DataType(sql, new ObjectName("", dataType, "", dataType), false, null, characterSet, collation);
    }

    private static ObjectName name(String schema, String name)
    {
        return new ObjectName(schema, name, MySqlQuoting.quoteIdentifier(schema), MySqlQuoting.quoteIdentifier(name));
    }

    /** What {@code SHOW CREATE} prints of an object whose second column is its SQL mode, and the column {@code statement} its statement. */
    private static Definition showCreate(Connection connection, String kind, ObjectName name, int statementColumn) throws SQLException
    {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SHOW CREATE " + kind + " " + name.sql())) {
            if (!rs.next()) {
                throw new SQLException("SHOW CREATE " + kind + " returned nothing for " + name);
            }
            return new Definition(Objects.requireNonNullElse(rs.getString(2), ""), rs.getString(statementColumn));
        }
    }

    private static String showCreate(Connection connection, String kind, ObjectName name) throws SQLException
    {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SHOW CREATE " + kind + " " + name.sql())) {
            if (!rs.next()) {
                throw new SQLException("SHOW CREATE " + kind + " returned nothing for " + name);
            }
            return requireValue(rs.getString(2), "SHOW CREATE " + kind + " of " + name);
        }
    }

    private static @Nullable String emptyToNull(@Nullable String value)
    {
        return value == null || value.isEmpty() ? null : value;
    }

    private static String requireValue(@Nullable String value, String what) throws SQLException
    {
        if (value == null) {
            throw new SQLException("MySQL returned no " + what);
        }
        return value;
    }
}

package org.framefork.schema.dump.internal.mysql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.UnreadableDefinitionMode;
import org.framefork.schema.dump.View;
import org.jspecify.annotations.Nullable;

/**
 * Loads a live MySQL 8.4+ schema into a {@link SchemaModel}, from {@code SHOW CREATE} and {@code information_schema}: the schemas with their default
 * collations, the tables, the views with their columns, and the functions and procedures with their parameters.
 *
 * <p>The model holds each {@code SHOW CREATE} statement untouched, and next to it what the renderer may leave out of it: the {@code AUTO_INCREMENT}
 * counter and the other options of a table, and the definer of a view.
 *
 * <p>The connection needs to see the tables and views of the schemas: {@code SELECT} on them. {@code EXECUTE} on the schemas lets it see their routines;
 * the model has none, and the load does not fail, when the connection sees none. Without {@code SHOW VIEW}, the model holds a view without its
 * definition; without the global privilege {@code SHOW_ROUTINE}, it holds a routine without its definition, or fails as
 * {@link LoadOptions#unreadableDefinitions()} says. A MySQL model has no dependencies between objects, so {@link LoadOptions#dependencies()} changes
 * nothing. It uses {@code java.sql} only; the caller
 * brings the JDBC driver.
 *
 * <p>Internal: {@link org.framefork.schema.dump.SchemaLoader} is the API.
 */
public final class MySqlLoader
{

    /** MySQL's error of a missing privilege on a table, such as {@code SHOW VIEW}. */
    private static final int TABLE_ACCESS_DENIED = 1142;

    private MySqlLoader()
    {
    }

    public static SchemaModel load(Connection connection, LoadOptions options) throws SQLException
    {
        List<String> schemas = options.schemas().isEmpty() ? defaultSchemas(connection) : options.schemas();
        Set<ObjectKind> kinds = options.kinds();
        List<DatabaseObject> objects = new ArrayList<>();
        for (String schema : schemas) {
            // The routines take their schema's default collation, also without the kind.
            boolean withRoutines = kinds.contains(ObjectKind.FUNCTION) || kinds.contains(ObjectKind.PROCEDURE);
            Schema loaded = kinds.contains(ObjectKind.SCHEMA) || withRoutines ? schema(connection, schema, !kinds.contains(ObjectKind.SCHEMA)) : null;
            if (loaded != null) {
                objects.add(loaded);
            }
            if (kinds.contains(ObjectKind.TABLE) || kinds.contains(ObjectKind.VIEW)) {
                objects.addAll(relations(connection, schema, options));
            }
            if (withRoutines) {
                objects.addAll(routines(connection, schema, options));
            }
        }
        if (options.unreadableDefinitions() == UnreadableDefinitionMode.FAIL) {
            failOnUnreadableDefinitions(objects);
        }
        return new SchemaModel(Dialect.MYSQL, schemas, objects);
    }

    /** @throws SQLException when the user may not read the definition of an object, naming each with the privilege it lacks */
    private static void failOnUnreadableDefinitions(List<DatabaseObject> objects) throws SQLException
    {
        List<String> unreadable = objects.stream().filter(object -> !object.definitionReadable())
            .map(object -> switch (object) {
                case View view -> "the view " + view.name() + " (SHOW VIEW)";
                case Routine routine -> "the " + (routine.type() == Routine.Type.PROCEDURE ? "procedure " : "function ") + routine.name() + " (SHOW_ROUTINE)";
                default -> "the " + object.kind().name().toLowerCase(Locale.ROOT) + " " + object.name();
            })
            .sorted().toList();
        if (!unreadable.isEmpty()) {
            throw new SQLException("MySQL does not show this user the definitions of " + String.join(", ", unreadable) + ". Grant the user the privileges in"
                + " parentheses, leave the objects out with the excludes or the kinds, or load them as signatures with the unreadable definitions mode signatures");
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

    private static @Nullable Schema schema(Connection connection, String schema, boolean dependency) throws SQLException
    {
        try (PreparedStatement statement = connection.prepareStatement("SELECT DEFAULT_COLLATION_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                String quoted = MySqlQuoting.quoteIdentifier(schema);
                return new Schema(new ObjectName(schema, schema, quoted, quoted), null, rs.getString(1), dependency, List.of());
            }
        }
    }

    /** The tables and views of the schema that the options select. */
    private static List<DatabaseObject> relations(Connection connection, String schema, LoadOptions options) throws SQLException
    {
        List<RelationRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT TABLE_NAME, TABLE_TYPE, TABLE_COMMENT, CREATE_OPTIONS FROM information_schema.TABLES WHERE TABLE_SCHEMA = ? AND TABLE_TYPE IN ('BASE TABLE', 'VIEW')")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "TABLE_NAME");
                    boolean view = "VIEW".equals(rs.getString(2));
                    if (options.selects(schema, name) && options.kinds().contains(view ? ObjectKind.VIEW : ObjectKind.TABLE)) {
                        String createOptions = Objects.requireNonNullElse(rs.getString(4), "");
                        rows.add(new RelationRow(name(schema, name), view, emptyToNull(rs.getString(3)), List.of(createOptions.split(" ")).contains("partitioned")));
                    }
                }
            }
        }
        Map<String, ViewRow> views = rows.stream().anyMatch(RelationRow::view) ? views(connection, schema) : Map.of();
        List<DatabaseObject> result = new ArrayList<>();
        for (RelationRow row : rows) {
            result.add(row.view() ? view(connection, row.name(), views.get(row.name().name())) : table(row.name(), row.comment(), row.partitioned(), showCreate(connection, "TABLE", row.name())));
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
        return new Table(name, partitioned ? Table.Type.PARTITIONED : Table.Type.ORDINARY, false, false, null, null, null, List.of(), List.of(), List.of(), List.of(), comment,
            false, List.of(), showCreate, autoIncrement, options);
    }

    /** What {@code information_schema.VIEWS} says of a view. Its definition is empty when the connection may not see it. */
    private record ViewRow(String definition, @Nullable String definer)
    {
    }

    /** The views of the schema, by name. */
    private static Map<String, ViewRow> views(Connection connection, String schema) throws SQLException
    {
        Map<String, ViewRow> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT TABLE_NAME, VIEW_DEFINITION, DEFINER FROM information_schema.VIEWS WHERE TABLE_SCHEMA = ?")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(requireValue(rs.getString(1), "TABLE_NAME"), new ViewRow(Objects.requireNonNullElse(rs.getString(2), ""), rs.getString(3)));
                }
            }
        }
        return result;
    }

    /** A view, without its definition when the connection may not see it. MySQL then shows an empty one, and refuses {@code SHOW CREATE VIEW}. */
    private static View view(Connection connection, ObjectName name, @Nullable ViewRow row) throws SQLException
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
        return new View(name, false, viewColumns(connection, name), definition, List.of(), null, false, List.of(), showCreate, row == null ? null : row.definer());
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
                        !"YES".equals(rs.getString(4)), rs.getString(5), null, emptyToNull(rs.getString(6))));
                }
            }
        }
        return columns;
    }

    /** The functions and procedures of the schema that the options select. */
    private static List<Routine> routines(Connection connection, String schema, LoadOptions options) throws SQLException
    {
        List<RoutineRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT ROUTINE_NAME, ROUTINE_TYPE, DTD_IDENTIFIER, DATA_TYPE, CHARACTER_SET_NAME, COLLATION_NAME, ROUTINE_COMMENT, EXTERNAL_LANGUAGE"
                + " FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = ? AND ROUTINE_TYPE IN ('FUNCTION', 'PROCEDURE')")) {
            statement.setString(1, schema);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = requireValue(rs.getString(1), "ROUTINE_NAME");
                    boolean function = "FUNCTION".equals(rs.getString(2));
                    if (!options.selects(schema, name) || !options.kinds().contains(function ? ObjectKind.FUNCTION : ObjectKind.PROCEDURE)) {
                        continue;
                    }
                    DataType returnType = function ? dataType(requireValue(rs.getString(3), "DTD_IDENTIFIER"), requireValue(rs.getString(4), "DATA_TYPE"), rs.getString(5), rs.getString(6))
                        : null;
                    rows.add(new RoutineRow(name(schema, name), function ? Routine.Type.FUNCTION : Routine.Type.PROCEDURE, returnType, emptyToNull(rs.getString(7)),
                        Objects.requireNonNullElse(rs.getString(8), "SQL")));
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
                0, null, definition.statement(), null, null, null, row.comment(), false, List.of(), row.language(), definition.statement() == null ? null : definition.sqlMode()));
        }
        return result;
    }

    /** A routine as {@code information_schema.ROUTINES} describes it; {@code returnType} is null for a procedure. */
    private record RoutineRow(ObjectName name, Routine.Type type, @Nullable DataType returnType, @Nullable String comment, String language)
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

    private static DataType dataType(String sql, String dataType, @Nullable String characterSet, @Nullable String collation)
    {
        return new DataType(sql, new ObjectName("", dataType, "", dataType), false, null, characterSet, collation);
    }

    private static ObjectName name(String schema, String name)
    {
        return new ObjectName(schema, name, MySqlQuoting.quoteIdentifier(schema), MySqlQuoting.quoteIdentifier(name));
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

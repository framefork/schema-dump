package org.framefork.schema.dump.internal.postgres;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.framefork.schema.dump.CatalogOption;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectName;
import org.jspecify.annotations.Nullable;

/**
 * Reads the parts of the model that several catalog queries return, by the names of their columns.
 *
 * <p>An object name {@code <prefix>} comes as the columns {@code <prefix>_schema}, {@code <prefix>_name}, {@code <prefix>_quoted_schema} and
 * {@code <prefix>_quoted_name}. A data type comes as {@link #TYPE_COLUMNS} names them.
 */
final class PostgresRows
{

    /**
     * The columns of a data type, of the {@code pg_type} rows {@code t} (the type), {@code e} (its element type, or {@code t} itself when it is no
     * array) and the {@code pg_namespace} rows {@code tn} and {@code en} of both. The query adds {@code formatted_type}, the type as {@code format_type}
     * prints it, and {@code dimensions}, the number of dimensions of an array, 0 for any other type.
     */
    static final String TYPE_COLUMNS = """
        tn.nspname AS type_schema, t.typname AS type_name, quote_ident(tn.nspname) AS type_quoted_schema, quote_ident(t.typname) AS type_quoted_name,
            t.typtype = 'p' AS pseudo,
            CASE WHEN en.nspname <> 'pg_catalog' THEN quote_ident(en.nspname) || '.' || quote_ident(e.typname) END AS qualified_type,
            CASE WHEN e.oid <> t.oid THEN en.nspname END AS element_schema, CASE WHEN e.oid <> t.oid THEN e.typname END AS element_name,
            CASE WHEN e.oid <> t.oid THEN quote_ident(en.nspname) END AS element_quoted_schema, CASE WHEN e.oid <> t.oid THEN quote_ident(e.typname) END AS element_quoted_name""";

    /** The element type {@code e} of the type {@code t}: the type of its elements when it is an array, otherwise the type itself. */
    static final String ELEMENT_TYPE = "pg_type e ON e.oid = CASE WHEN EXISTS (SELECT FROM pg_type x WHERE x.oid = t.typelem AND x.typarray = t.oid) THEN t.typelem ELSE t.oid END";

    private PostgresRows()
    {
    }

    static ObjectName objectName(ResultSet row, String prefix) throws SQLException
    {
        return new ObjectName(row.getString(prefix + "_schema"), row.getString(prefix + "_name"), row.getString(prefix + "_quoted_schema"), row.getString(prefix + "_quoted_name"));
    }

    static @Nullable ObjectName nullableObjectName(ResultSet row, String prefix) throws SQLException
    {
        return row.getString(prefix + "_schema") == null ? null : objectName(row, prefix);
    }

    /** An identifier from the columns {@code <prefix>} and {@code <prefix>_quoted}, or null when the first is null. */
    static @Nullable Identifier identifier(ResultSet row, String prefix) throws SQLException
    {
        String name = row.getString(prefix);
        return name == null ? null : new Identifier(name, row.getString(prefix + "_quoted"));
    }

    /** The options of a {@code text[]} column of {@code name=value} texts, such as {@code reloptions}, in their order; empty for null. */
    static List<CatalogOption> options(ResultSet row, String column) throws SQLException
    {
        Array array = row.getArray(column);
        if (array == null) {
            return List.of();
        }
        List<CatalogOption> result = new ArrayList<>();
        for (Object option : (Object[]) array.getArray()) {
            String text = String.valueOf(option);
            int at = text.indexOf('=');
            result.add(at < 0 ? new CatalogOption(text, "") : new CatalogOption(text.substring(0, at), text.substring(at + 1)));
        }
        return result;
    }

    static DataType dataType(ResultSet row) throws SQLException
    {
        return new DataType(type(row.getString("formatted_type"), row.getString("qualified_type"), row.getInt("dimensions")), objectName(row, "type"), row.getBoolean("pseudo"),
            nullableObjectName(row, "element"), null, null);
    }

    /**
     * A type in SQL, with its schema when it is outside {@code pg_catalog}, which {@code format_type} leaves out of a type on the {@code search_path}.
     *
     * @param formatted the type as {@code format_type} prints it, with its arguments, and without a schema that is on the {@code search_path}
     * @param qualified the name of the type, or of the elements of an array, with its schema; null for a built-in type
     * @param dimensions the number of dimensions of an array, 0 for any other type
     */
    static String type(String formatted, @Nullable String qualified, int dimensions)
    {
        String element = dimensions > 0 && formatted.endsWith("[]") ? formatted.substring(0, formatted.length() - 2) : formatted;
        if (qualified != null) {
            element = qualified + (element.endsWith(")") ? element.substring(element.lastIndexOf('(')) : "");
        }
        return element + "[]".repeat(dimensions);
    }
}

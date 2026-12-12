package org.framefork.schema.dump.format;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The select that stands for a PostgreSQL view's own one when the file holds only signatures of views: the view's columns and no rows. PostgreSQL prints no
 * comment in a view's select, so the one that starts the placeholder tells a reader a placeholder from a real select.
 */
public final class PostgresViewPlaceholder
{

    /** What a placeholder starts with. */
    public static final String MARKER = "/* " + PostgresRoutinePlaceholder.MESSAGE + " */";

    private PostgresViewPlaceholder()
    {
    }

    /**
     * A column of a view.
     *
     * @param name its name as an SQL identifier
     * @param type its type in SQL
     */
    public record Column(String name, String type)
    {
    }

    /** The placeholder of a view with these columns. */
    public static String select(List<Column> columns)
    {
        String list = columns.stream().map(column -> "\n  NULL::" + column.type() + " AS " + column.name()).collect(Collectors.joining(","));
        return MARKER + "\nSELECT" + list + "\nWHERE false";
    }

    /** Whether the select is a placeholder. */
    public static boolean isPlaceholder(String select)
    {
        return select.startsWith(MARKER);
    }
}

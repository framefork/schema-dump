package org.framefork.schema.dump.format;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The select that stands for a MySQL view's own one when the file holds only signatures of views: the view's columns and no rows. MySQL prints no view's
 * select in this form, so a reader knows a placeholder from a real select by comparing it with {@link #select(List)} of the view's columns.
 */
public final class MySqlViewPlaceholder
{

    private MySqlViewPlaceholder()
    {
    }

    /** The placeholder of a view with these columns, by their names as MySQL stores them. */
    public static String select(List<String> columns)
    {
        return columns.stream()
            .map(column -> "NULL AS `" + column.replace("`", "``") + "`")
            .collect(Collectors.joining(", ", "select ", " from DUAL where false"));
    }

    /** Whether the select is the placeholder of a view with these columns. */
    public static boolean isPlaceholder(String select, List<String> columns)
    {
        return select.equals(select(columns));
    }
}

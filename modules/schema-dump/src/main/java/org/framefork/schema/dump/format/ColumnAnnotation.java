package org.framefork.schema.dump.format;

import java.util.ArrayList;
import java.util.List;

/**
 * The {@link Annotations#COLUMN} lines above a view, one per column in the view's column order, which state the column types that no DDL of a view states.
 * The payload is the column's name and type in the dialect's column definition syntax:
 *
 * <pre>
 * -- @column `id` bigint unsigned NOT NULL
 * -- @column total numeric(12,2)
 * </pre>
 */
public final class ColumnAnnotation
{

    /** What every column annotation line starts with. */
    public static final String MARKER = Annotations.line(Annotations.COLUMN, "");

    private ColumnAnnotation()
    {
    }

    /** Whether the line is a column annotation. */
    public static boolean isColumnLine(String line)
    {
        return line.startsWith(MARKER);
    }

    /**
     * The line of a column's payload.
     *
     * @throws IllegalArgumentException when the payload does not fit on one line
     */
    public static String line(String payload)
    {
        return Annotations.line(Annotations.COLUMN, payload);
    }

    /**
     * The payload of a column annotation line, the part after {@link #MARKER}.
     *
     * @throws IllegalArgumentException when the line is no column annotation
     */
    public static String payload(String line)
    {
        if (!isColumnLine(line)) {
            throw new IllegalArgumentException("Not a column annotation line: " + line);
        }
        return line.substring(MARKER.length());
    }

    /**
     * Separates the column annotations among the comment lines above a statement from the other comments.
     *
     * @param commentLines the comment lines above a statement, in file order
     */
    public static Split split(List<String> commentLines)
    {
        List<String> payloads = new ArrayList<>();
        List<Integer> indexes = new ArrayList<>();
        List<String> otherComments = new ArrayList<>();
        for (int i = 0; i < commentLines.size(); i++) {
            String line = commentLines.get(i);
            if (isColumnLine(line)) {
                payloads.add(payload(line));
                indexes.add(i);
            } else {
                otherComments.add(line);
            }
        }
        return new Split(payloads, indexes, otherComments);
    }

    /**
     * The comment lines above a statement, separated.
     *
     * @param payloads the payloads of the column annotations, in file order
     * @param indexes where each payload's line is among the comment lines, for an error that names the line
     * @param otherComments every other comment line, in file order
     */
    public record Split(List<String> payloads, List<Integer> indexes, List<String> otherComments)
    {

        public Split
        {
            payloads = List.copyOf(payloads);
            indexes = List.copyOf(indexes);
            otherComments = List.copyOf(otherComments);
        }

        public boolean hasColumns()
        {
            return !payloads.isEmpty();
        }
    }
}

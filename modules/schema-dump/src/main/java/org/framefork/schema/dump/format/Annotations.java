package org.framefork.schema.dump.format;

/**
 * The comment lines above a statement that carry what its SQL cannot state, one fact per line: {@code -- @<name>}, then a space and the payload when the
 * annotation has one. A plain comment keeps the file valid SQL that any client loads unchanged. A reader of the file finds them with {@link #isAnnotation},
 * {@link #name} and {@link #payload}.
 */
public final class Annotations
{

    /** What every annotation line starts with. */
    public static final String PREFIX = "-- @";

    /** Above a view, one per column: the column's name and type, see {@link ColumnAnnotation}. */
    public static final String COLUMN = "@column";

    /**
     * Above a view that has no columns, since a view without {@link #COLUMN} lines looks like one whose columns were left out. The renderer writes it with
     * the column annotations, as {@link org.framefork.schema.dump.RenderOptions#columnAnnotations()} says, not with
     * {@link org.framefork.schema.dump.RenderOptions#annotations()}.
     */
    public static final String NO_COLUMNS = "@no-columns";

    /** Above a routine that shares its schema and name with others: its number among them, which follows the order of their OIDs as text. */
    public static final String OVERLOAD = "@overload";

    /** Above the first, by the text of its arguments, of several functions of a schema and name that return sets. */
    public static final String TABLE = "@table";

    /** Above an aggregate: the type it returns, which its statement does not state. */
    public static final String RETURNS = "@returns";

    /** Above a table: a foreign key that the database made out of one of a partitioned table, which no statement creates: its name and definition. */
    public static final String CONSTRAINT = "@constraint";

    /** Above a table: the index of the referenced table that a foreign key uses, where several cover its columns: the key's name and the index's name. */
    public static final String REFERENCES = "@references";

    /** Above what uses arrays of a type whose array type has an unusual name: the element type with its schema, and the array type's name. */
    public static final String ARRAY_TYPE = "@array-type";

    /** Above an object that is in the file only because a selected object needs it, and that the selection did not take. */
    public static final String NOT_GENERATED = "@not-generated";

    private Annotations()
    {
    }

    /** The line of an annotation without a payload, such as {@code -- @not-generated}. */
    public static String line(String annotation)
    {
        return "-- " + annotation;
    }

    /**
     * The line of an annotation with its payload, such as {@code -- @overload 2}.
     *
     * @throws IllegalArgumentException when the payload does not fit on one line
     */
    public static String line(String annotation, String payload)
    {
        if (payload.indexOf('\n') >= 0 || payload.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("An annotation must fit on one line: " + annotation + " " + payload);
        }
        return "-- " + annotation + " " + payload;
    }

    /** Whether the line is an annotation. */
    public static boolean isAnnotation(String line)
    {
        return line.startsWith(PREFIX);
    }

    /**
     * The name of an annotation line, such as {@code @overload}.
     *
     * @throws IllegalArgumentException when the line is no annotation
     */
    public static String name(String line)
    {
        requireAnnotation(line);
        int space = line.indexOf(' ', PREFIX.length());
        return line.substring("-- ".length(), space < 0 ? line.length() : space);
    }

    /**
     * The payload of an annotation line, the part after its name and a space, or the empty string when it has none.
     *
     * @throws IllegalArgumentException when the line is no annotation
     */
    public static String payload(String line)
    {
        requireAnnotation(line);
        int space = line.indexOf(' ', PREFIX.length());
        return space < 0 ? "" : line.substring(space + 1);
    }

    private static void requireAnnotation(String line)
    {
        if (!isAnnotation(line)) {
            throw new IllegalArgumentException("Not an annotation line: " + line);
        }
    }
}

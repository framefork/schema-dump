package org.framefork.schema.dump.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.SchemaRenderException;

/**
 * The layout every dialect's rendered file shares, so every file has the same shape whichever dialect it was loaded from.
 *
 * <ul>
 *   <li>the objects ordered by {@link ObjectKind}, in its declaration order (schemas, types, domains, sequences, tables, functions,
 *       procedures, views, materialized views),
 *       then by schema, then by name, in Unicode code point order, so the order depends on no database collation;</li>
 *   <li>each object as its header lines, then its statement followed by {@code ;};</li>
 *   <li>a blank line between objects, and a line break at the end of the file.</li>
 * </ul>
 *
 * <p>For example, as the MySQL renderer writes a table and a view:
 *
 * <pre>
 * CREATE TABLE `app`.`orders` (…) ENGINE=InnoDB;
 *
 * -- @column `id` bigint unsigned NOT NULL
 * CREATE … VIEW `app`.`order_totals` AS select …;
 * </pre>
 */
public final class RenderedFile
{

    /** What ends every statement. */
    public static final String TERMINATOR = ";";

    /** What separates two objects: a blank line. */
    public static final String SEPARATOR = "\n\n";

    /** By {@link ObjectKind} in declaration order, then by schema and then name, in Unicode code point order. */
    public static final Comparator<RenderedObject> ORDER = Comparator.comparing(RenderedObject::kind)
        .thenComparing(RenderedObject::schema, RenderedFile::compareCodePoints)
        .thenComparing(RenderedObject::name, RenderedFile::compareCodePoints);

    private RenderedFile()
    {
    }

    /**
     * The file's content, the objects in {@link #ORDER} whatever order they come in.
     *
     * @return the content, or the empty string when there are no objects
     * @throws SchemaRenderException when two objects of the same kind have the same schema and name; objects of different kinds may share a name
     */
    public static String join(Collection<RenderedObject> objects)
    {
        List<RenderedObject> sorted = sorted(objects);
        Set<String> seen = new HashSet<>();
        List<String> parts = new ArrayList<>(sorted.size());
        for (RenderedObject object : sorted) {
            if (!seen.add(object.kind() + " " + object.schema() + "." + object.name())) {
                throw new SchemaRenderException("The " + object.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " " + object.schema() + "." + object.name() + " is in the file twice");
            }
            StringBuilder part = new StringBuilder();
            for (String line : object.headerLines()) {
                part.append(line).append('\n');
            }
            part.append(object.statement()).append(TERMINATOR);
            parts.add(part.toString());
        }
        return parts.isEmpty() ? "" : String.join(SEPARATOR, parts) + "\n";
    }

    /** The objects in {@link #ORDER}. */
    public static List<RenderedObject> sorted(Collection<RenderedObject> objects)
    {
        return objects.stream().sorted(ORDER).toList();
    }

    /** Compares by Unicode code point, where {@link String#compareTo} compares UTF-16 units, which orders some characters differently. */
    static int compareCodePoints(String left, String right)
    {
        int i = 0;
        int j = 0;
        while (i < left.length() && j < right.length()) {
            int a = left.codePointAt(i);
            int b = right.codePointAt(j);
            if (a != b) {
                return Integer.compare(a, b);
            }
            i += Character.charCount(a);
            j += Character.charCount(b);
        }
        return Integer.compare(left.length() - i, right.length() - j);
    }

}

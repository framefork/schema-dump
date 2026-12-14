package org.framefork.schema.dump.internal;

import java.util.List;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.SchemaRenderException;

/**
 * One object of a rendered file, as a dialect's renderer hands it to {@link RenderedFile#join}.
 *
 * @param schema the object's schema, or the schema itself for an {@link ObjectKind#SCHEMA}
 * @param name the object's name, unique among the schema's objects of its kind. A dialect that allows overloaded routines adds the argument types, as in
 *     {@code add(integer, integer)}, so each overload is an object of its own. For an {@link ObjectKind#SCHEMA}, the schema's name again.
 * @param kind what the object is, which decides its place in the file
 * @param headerLines the comment lines above the statement, such as annotations, each without a line break
 * @param statement the statement, schema-qualified, without its terminating {@code ;}; a dialect that needs several statements for one object,
 *     such as a table and its indexes, joins them here with their terminators and leaves out only the last one
 */
public record RenderedObject(String schema, String name, ObjectKind kind, List<String> headerLines, String statement)
{

    public RenderedObject
    {
        headerLines = List.copyOf(headerLines);
        for (String line : headerLines) {
            if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
                throw new SchemaRenderException("A header line of " + schema + "." + name + " spans more than one line: " + line);
            }
        }
        if (kind == ObjectKind.SCHEMA && !schema.equals(name)) {
            throw new SchemaRenderException("The schema " + schema + " has to be the name of its own object, not " + name);
        }
        if (statement.stripTrailing().endsWith(";")) {
            throw new SchemaRenderException("The statement of " + schema + "." + name + " must not end with ';', RenderedFile adds it");
        }
    }

    public static RenderedObject of(ObjectKind kind, String schema, String name, String statement)
    {
        return new RenderedObject(schema, name, kind, List.of(), statement);
    }

    public static RenderedObject table(String schema, String name, String statement)
    {
        return new RenderedObject(schema, name, ObjectKind.TABLE, List.of(), statement);
    }

    public static RenderedObject view(String schema, String name, List<String> headerLines, String statement)
    {
        return new RenderedObject(schema, name, ObjectKind.VIEW, headerLines, statement);
    }

}

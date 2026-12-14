package org.framefork.schema.dump.internal;

import java.util.ArrayList;
import java.util.List;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.SchemaRenderException;

/**
 * One statement of a rendered file, as a dialect's renderer hands it to {@link RenderedFile#join}: the statement of a model object, or a statement that
 * belongs to another object of the file, its owner, such as a foreign key added after its table.
 *
 * @param kind what the statement is, which decides its place in the file
 * @param schema the object's schema, or the schema itself for a {@link StatementKind#SCHEMA}
 * @param parent for a statement that belongs to another object, see {@link StatementKind#ownedByAnother()}, the owner's name in the same schema; empty for
 *     the statement of a model object
 * @param name the object's name, unique among the schema's objects of its kind, or among the owner's statements of its kind. A dialect that allows
 *     overloaded routines adds the argument types, as in {@code add(integer, integer)}, so each overload is an object of its own. For a
 *     {@link StatementKind#SCHEMA}, the schema's name again.
 * @param headerLines the comment lines above the statement, such as annotations, each without a line break
 * @param statement the statement, schema-qualified, without its terminating {@code ;}; a dialect that needs several statements for one object,
 *     such as a table and its indexes, joins them here with their terminators and leaves out only the last one
 * @param dependsOn the statements that this one needs, which {@link org.framefork.schema.dump.RenderOrder#LOAD} puts before it when the file holds them
 */
public record RenderedObject(StatementKind kind, String schema, String parent, String name, List<String> headerLines, String statement, List<Edge> dependsOn)
{

    public RenderedObject
    {
        headerLines = List.copyOf(headerLines);
        dependsOn = List.copyOf(dependsOn);
        for (String line : headerLines) {
            if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
                throw new SchemaRenderException("A header line of " + schema + "." + name + " spans more than one line: " + line);
            }
        }
        if (kind == StatementKind.SCHEMA && !schema.equals(name)) {
            throw new SchemaRenderException("The schema " + schema + " has to be the name of its own object, not " + name);
        }
        if (kind.ownedByAnother() == parent.isEmpty()) {
            throw new SchemaRenderException("The " + kind.display() + " " + schema + "." + name + (parent.isEmpty() ? " needs the object it belongs to" : " belongs to no other object, not " + parent));
        }
        if (statement.stripTrailing().endsWith(";")) {
            throw new SchemaRenderException("The statement of " + schema + "." + name + " must not end with ';', RenderedFile adds it");
        }
    }

    /** The statement of a model object, which needs no other statement of the file. */
    public RenderedObject(String schema, String name, ObjectKind kind, List<String> headerLines, String statement)
    {
        this(StatementKind.of(kind), schema, "", name, headerLines, statement, List.of());
    }

    /** What identifies the statement in its file. */
    public Id id()
    {
        return new Id(kind, schema, parent, name);
    }

    /** The statement, needing the statements {@code dependsOn} instead of its own. */
    public RenderedObject withDependsOn(List<Edge> dependsOn)
    {
        return new RenderedObject(kind, schema, parent, name, headerLines, statement, dependsOn);
    }

    /** The statement with another text. */
    public RenderedObject withStatement(String statement)
    {
        return new RenderedObject(kind, schema, parent, name, headerLines, statement, dependsOn);
    }

    /** The statement with other header lines. */
    public RenderedObject withHeaderLines(List<String> headerLines)
    {
        return new RenderedObject(kind, schema, parent, name, headerLines, statement, dependsOn);
    }

    /**
     * A statement that belongs to {@code owner}, in its schema, and that needs the owner and the {@code others}, each for the {@code reason}.
     *
     * @param name the statement's name, unique among the owner's statements of its kind, such as the name of a constraint
     */
    public static RenderedObject ownedBy(RenderedObject owner, StatementKind kind, String name, String statement, Reference.Reason reason, List<Id> others)
    {
        List<Edge> edges = new ArrayList<>();
        edges.add(new Edge(owner.id(), reason));
        others.forEach(other -> edges.add(new Edge(other, reason)));
        return new RenderedObject(kind, owner.schema(), owner.name(), name, List.of(), statement, edges);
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

    /**
     * What identifies a statement in its file.
     *
     * @param kind the statement's kind
     * @param schema its schema
     * @param parent the name of the object it belongs to, or empty
     * @param name its name, with the argument types of a routine where the dialect has overloads
     */
    public record Id(StatementKind kind, String schema, String parent, String name)
    {

        /** The statement of a model object. */
        public Id(ObjectKind kind, String schema, String name)
        {
            this(StatementKind.of(kind), schema, "", name);
        }

        @Override
        public String toString()
        {
            if (kind == StatementKind.SCHEMA) {
                return "schema " + schema;
            }
            return parent.isEmpty() ? kind.display() + " " + schema + "." + name : kind.display() + " " + name + " of " + schema + "." + parent;
        }
    }

    /**
     * An edge to a statement that this one needs.
     *
     * @param target the statement it needs
     * @param reason why, see {@link LoadEdges}
     */
    public record Edge(Id target, Reference.Reason reason)
    {
    }
}

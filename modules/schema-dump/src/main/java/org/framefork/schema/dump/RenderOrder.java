package org.framefork.schema.dump;

/** The order of the objects in a file of {@link SchemaRenderer}. */
public enum RenderOrder
{

    /**
     * An order in which the file loads into an empty database: every object comes after the objects of the file that it needs, along
     * {@link DatabaseObject#dependsOn()}, and after its schema. A {@link Reference.Reason#FOREIGN_KEY} or {@link Reference.Reason#OWNED_BY} edge does not
     * order the object's own statement, so tables that reference each other, or a sequence and the table that owns it, do not fail as a cycle.
     *
     * <p>Where the edges leave a choice, the objects come by kind (schemas, extensions, foreign-data wrappers, foreign servers, sequences, types, domains,
     * tables, functions, procedures, views, materialized views, triggers, rules, events, policies, grants), then by schema, then by table for triggers and
     * rules, then by name, in Unicode code point order. Sequences come before types, because PostgreSQL refuses a sequence with the name
     * of a type in its schema, while the type loads after the sequence. When the objects of the file need each other in a cycle, the renderer fails with a
     * {@link SchemaRenderException} that names the cycle.
     */
    LOAD,

    /**
     * By kind in the declaration order of {@link ObjectKind} (schemas, types, domains, sequences, tables, functions, procedures, views, materialized views,
     * extensions, foreign-data wrappers, foreign servers, triggers, rules, events), then by schema, then by table for triggers and rules, then by name, in Unicode
     * code point order. The edges between the objects do not change it, so the place of an object depends only on
     * its own kind and name. Such a file does not always load into an empty database.
     */
    CANONICAL,
}

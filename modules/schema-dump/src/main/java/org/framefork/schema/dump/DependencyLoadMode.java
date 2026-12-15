package org.framefork.schema.dump;

/**
 * Whether {@link SchemaLoader} reads the objects that the selected ones need, along {@link DatabaseObject#dependsOn()}, while the load options do not
 * select them: on PostgreSQL the tables, views and composite types whose rows a selected function returns, and the domains that a loaded column or domain
 * is of; on MySQL the tables, views and functions that a view's select reads and calls, with their schemas.
 */
public enum DependencyLoadMode
{

    /** It reads them and marks them as {@link DatabaseObject#dependency()}. */
    LOAD,

    /**
     * It leaves them out. The references to them stay, so the model holds references without a target, and {@link SchemaRenderer} fails on them unless
     * its {@link RenderOptions#dependencies()} is {@link DependencyRenderMode#SKIP}. A PostgreSQL range type that only its selected multirange type needs is
     * left out too, without a reference, so the renderer does not fail on it.
     *
     * <p>The schemas that MySQL routines take their default collation from, which the loader reads as dependencies when {@link LoadOptions#kinds()} leaves
     * out {@link ObjectKind#SCHEMA}, are loaded either way.
     */
    IGNORE,
}

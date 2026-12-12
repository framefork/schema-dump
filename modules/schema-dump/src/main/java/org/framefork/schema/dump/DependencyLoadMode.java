package org.framefork.schema.dump;

/**
 * Whether {@link SchemaLoader} reads the objects that the selected ones need, along {@link DatabaseObject#dependsOn()}, while the load options do not
 * select them: the tables, views and composite types whose rows a selected function returns, and the domains that a loaded column or domain is of.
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
     * <p>A MySQL model has no dependencies between objects, so on MySQL this changes nothing. The schemas that MySQL routines take their default
     * collation from, which the loader reads as dependencies when {@link LoadOptions#kinds()} leaves out {@link ObjectKind#SCHEMA}, are loaded either way.
     */
    IGNORE,
}

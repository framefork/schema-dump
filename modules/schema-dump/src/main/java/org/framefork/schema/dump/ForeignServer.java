package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A PostgreSQL foreign server that a loaded foreign table reads from, unless an extension owns it. It belongs to no schema: the schema of its name is empty.
 * The loader never reads the user mappings, whose options hold passwords.
 *
 * @param name its name, with an empty schema
 * @param wrapper the foreign-data wrapper it uses
 * @param type its type, or null
 * @param version its version, or null
 * @param options its options, in their order, such as the host and database it connects to
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record ForeignServer(ObjectName name, Identifier wrapper, @Nullable String type, @Nullable String version, List<CatalogOption> options, @Nullable String comment,
    boolean dependency, List<Reference> dependsOn, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public ForeignServer(ObjectName name, Identifier wrapper, @Nullable String type, @Nullable String version, List<CatalogOption> options, @Nullable String comment, boolean dependency,
        List<Reference> dependsOn)
    {
        this(name, wrapper, type, version, options, comment, dependency, dependsOn, null);
    }

    public ForeignServer
    {
        options = List.copyOf(options);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.FOREIGN_SERVER;
    }
}

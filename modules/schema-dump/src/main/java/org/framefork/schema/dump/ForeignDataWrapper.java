package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A PostgreSQL foreign-data wrapper that a loaded {@link ForeignServer} uses, unless an extension owns it. It belongs to no schema: the schema of its name is
 * empty.
 *
 * @param name its name, with an empty schema
 * @param handler its handler function, or null
 * @param validator its validator function, or null
 * @param options its options, in their order
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record ForeignDataWrapper(ObjectName name, @Nullable ObjectName handler, @Nullable ObjectName validator, List<CatalogOption> options, @Nullable String comment,
    boolean dependency, List<Reference> dependsOn) implements DatabaseObject
{

    public ForeignDataWrapper
    {
        options = List.copyOf(options);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.FOREIGN_DATA_WRAPPER;
    }
}

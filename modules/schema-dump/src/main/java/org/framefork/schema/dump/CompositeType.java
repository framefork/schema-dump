package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A composite type that no table or view defines.
 *
 * @param name the type's schema and name
 * @param attributes its attributes, in their order
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record CompositeType(ObjectName name, List<Column> attributes, @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public CompositeType(ObjectName name, List<Column> attributes, @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    {
        this(name, attributes, comment, dependency, dependsOn, null);
    }

    public CompositeType
    {
        attributes = List.copyOf(attributes);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TYPE;
    }
}

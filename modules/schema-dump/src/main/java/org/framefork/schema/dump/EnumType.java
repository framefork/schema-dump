package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An enum type.
 *
 * @param name the type's schema and name
 * @param labels its labels, in their sort order
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record EnumType(ObjectName name, List<String> labels, @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public EnumType(ObjectName name, List<String> labels, @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    {
        this(name, labels, comment, dependency, dependsOn, null);
    }

    public EnumType
    {
        labels = List.copyOf(labels);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TYPE;
    }
}

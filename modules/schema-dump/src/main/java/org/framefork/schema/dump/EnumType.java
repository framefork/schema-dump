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
 */
public record EnumType(ObjectName name, List<String> labels, @Nullable String comment, boolean dependency) implements DatabaseObject
{

    public EnumType
    {
        labels = List.copyOf(labels);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TYPE;
    }
}

package org.framefork.schema.dump;

import org.jspecify.annotations.Nullable;

/**
 * A schema that the load options name.
 *
 * @param name the schema, as both the schema and the name
 * @param comment the schema's comment, or null
 */
public record Schema(ObjectName name, @Nullable String comment) implements DatabaseObject
{

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.SCHEMA;
    }

    @Override
    public boolean dependency()
    {
        return false;
    }
}

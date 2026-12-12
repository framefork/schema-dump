package org.framefork.schema.dump;

import org.jspecify.annotations.Nullable;

/**
 * A schema that the load options name.
 *
 * @param name the schema, as both the schema and the name
 * @param comment the schema's comment, or null
 * @param defaultCollation the collation of the schema's text types that name none, on MySQL; null on PostgreSQL
 */
public record Schema(ObjectName name, @Nullable String comment, @Nullable String defaultCollation) implements DatabaseObject
{

    /** A schema without a default collation, as every PostgreSQL schema is. */
    public Schema(ObjectName name, @Nullable String comment)
    {
        this(name, comment, null);
    }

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

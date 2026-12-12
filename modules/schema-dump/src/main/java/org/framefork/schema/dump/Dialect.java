package org.framefork.schema.dump;

/** The database a {@link SchemaModel} was loaded from, which decides how {@link SchemaRenderer} writes it. */
public enum Dialect
{

    MYSQL,

    POSTGRESQL,
}

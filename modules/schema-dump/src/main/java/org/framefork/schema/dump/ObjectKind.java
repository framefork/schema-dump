package org.framefork.schema.dump;

/** What a {@link DatabaseObject} is. */
public enum ObjectKind
{

    /** A schema itself, with its comment. */
    SCHEMA,

    /** A user-defined type: an enum, a composite type or a range type. */
    TYPE,

    /** A domain: a data type with constraints. */
    DOMAIN,

    /** A sequence. */
    SEQUENCE,

    /** A table, with its columns, constraints and indexes. */
    TABLE,

    /** A function, also an aggregate. */
    FUNCTION,

    /** A procedure. */
    PROCEDURE,

    /** A view. */
    VIEW,

    /** A materialized view. */
    MATERIALIZED_VIEW,
}

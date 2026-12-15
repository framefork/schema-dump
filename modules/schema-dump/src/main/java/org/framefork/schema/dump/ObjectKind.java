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

    /** A PostgreSQL extension, which creates its own objects. */
    EXTENSION,

    /** A PostgreSQL foreign-data wrapper, which the foreign servers use. */
    FOREIGN_DATA_WRAPPER,

    /** A PostgreSQL foreign server, which the foreign tables read from. */
    FOREIGN_SERVER,

    /** A trigger on a table or view. */
    TRIGGER,

    /** A PostgreSQL rule on a table or view. */
    RULE,

    /** A MySQL event: a statement that the event scheduler runs on a schedule. */
    EVENT,
}

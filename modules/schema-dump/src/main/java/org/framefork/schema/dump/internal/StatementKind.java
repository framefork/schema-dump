package org.framefork.schema.dump.internal;

import java.util.List;
import java.util.Locale;
import org.framefork.schema.dump.ObjectKind;

/**
 * What a {@link RenderedObject} is, which decides its place in the file. The kinds of model objects come first, in the order of {@link ObjectKind}, which is
 * {@link org.framefork.schema.dump.RenderOrder#CANONICAL}. The kinds after them are statements that belong to another object of the file, their owner,
 * and that a renderer writes apart from the owner's statement, so they can come after objects that the owner's statement must not wait for.
 */
public enum StatementKind
{

    SCHEMA,
    TYPE,
    DOMAIN,
    SEQUENCE,
    TABLE,
    FUNCTION,
    PROCEDURE,
    VIEW,
    MATERIALIZED_VIEW,

    /** A constraint added to its table after the table, such as one that is {@code NOT VALID}, or a unique constraint that duplicates another one. */
    CONSTRAINT,

    /** A foreign key added to its table after the table, so tables that reference each other load. */
    FOREIGN_KEY,

    /** The {@code OWNED BY} of a sequence, after both the sequence and the table whose column owns it. */
    SEQUENCE_OWNER,

    /** A trigger on its table. */
    TRIGGER,

    /** The state of a trigger that is not the default, such as disabled, after the trigger. */
    TRIGGER_STATE,

    /** A rule on its table or view. */
    RULE,

    /** The privileges on an object. */
    GRANT;

    /**
     * The order that {@link org.framefork.schema.dump.RenderOrder#LOAD} prefers where the edges leave a choice: schemas, sequences before types, as
     * PostgreSQL refuses a sequence whose name a type of its schema already has, while the type loads after the sequence; then types, domains, tables, the
     * statements that go after the tables, routines and views, and at the end triggers, rules and grants.
     */
    static final List<StatementKind> LOAD = List.of(SCHEMA, SEQUENCE, TYPE, DOMAIN, TABLE, CONSTRAINT, FOREIGN_KEY, SEQUENCE_OWNER, FUNCTION, PROCEDURE, VIEW,
        MATERIALIZED_VIEW, TRIGGER, TRIGGER_STATE, RULE, GRANT);

    /** The kind of the statement of a model object. */
    public static StatementKind of(ObjectKind kind)
    {
        return switch (kind) {
            case SCHEMA -> SCHEMA;
            case TYPE -> TYPE;
            case DOMAIN -> DOMAIN;
            case SEQUENCE -> SEQUENCE;
            case TABLE -> TABLE;
            case FUNCTION -> FUNCTION;
            case PROCEDURE -> PROCEDURE;
            case VIEW -> VIEW;
            case MATERIALIZED_VIEW -> MATERIALIZED_VIEW;
        };
    }

    /** Whether the statement belongs to another object of the file, which {@link RenderedObject#parent()} names. */
    public boolean ownedByAnother()
    {
        return switch (this) {
            case SCHEMA, TYPE, DOMAIN, SEQUENCE, TABLE, FUNCTION, PROCEDURE, VIEW, MATERIALIZED_VIEW -> false;
            case CONSTRAINT, FOREIGN_KEY, SEQUENCE_OWNER, TRIGGER, TRIGGER_STATE, RULE, GRANT -> true;
        };
    }

    /** The kind in a message, such as {@code materialized view}. */
    public String display()
    {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Its place in {@link #LOAD}. */
    int loadRank()
    {
        return LOAD.indexOf(this);
    }
}

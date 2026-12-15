package org.framefork.schema.dump.internal;

import java.util.List;
import java.util.Locale;
import org.framefork.schema.dump.ObjectKind;

/**
 * What a {@link RenderedObject} is, which decides its place in the file. The kinds of model objects come first, in the order of {@link ObjectKind}, which is
 * {@link org.framefork.schema.dump.RenderOrder#CANONICAL}. Of them, a trigger and a rule belong to another object of the file, their table, which
 * {@link RenderedObject#parent()} names. The kinds after them are statements of no model object that belong to another object of the file, their owner,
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
    EXTENSION,
    FOREIGN_DATA_WRAPPER,
    FOREIGN_SERVER,

    /** A trigger, which belongs to its table or view. Its state, when it is not the default, follows in the same statement. */
    TRIGGER,

    /** A rule, which belongs to its table or view. */
    RULE,
    EVENT,

    /** A constraint added to its table after the table, such as one that is {@code NOT VALID}, or a unique constraint that duplicates another one. */
    CONSTRAINT,

    /** A foreign key added to its table after the table, so tables that reference each other load. */
    FOREIGN_KEY,

    /** The {@code OWNED BY} of a sequence, after both the sequence and the table whose column owns it. */
    SEQUENCE_OWNER,

    /** An index created after its table, as it calls a function that may take the table's rows. */
    INDEX,

    /** The value of a sequence, or of an identity column's sequence, set after it. */
    SEQUENCE_VALUE,

    /** A row-level security policy of a table. */
    POLICY,

    /** The privileges on an object. */
    GRANT;

    /**
     * The order that {@link org.framefork.schema.dump.RenderOrder#LOAD} prefers where the edges leave a choice: schemas, then the extensions, wrappers and
     * servers that objects of any kind use, sequences before types, as PostgreSQL refuses a sequence whose name a type of its schema already has, while the
     * type loads after the sequence; then types, domains, tables, the statements that go after the tables, routines and views, and at the end triggers,
     * rules, events, policies and grants.
     */
    static final List<StatementKind> LOAD = List.of(SCHEMA, EXTENSION, FOREIGN_DATA_WRAPPER, FOREIGN_SERVER, SEQUENCE, TYPE, DOMAIN, TABLE, CONSTRAINT, INDEX,
        FOREIGN_KEY, SEQUENCE_OWNER, SEQUENCE_VALUE, FUNCTION, PROCEDURE, VIEW, MATERIALIZED_VIEW, TRIGGER, RULE, EVENT, POLICY, GRANT);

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
            case EXTENSION -> EXTENSION;
            case FOREIGN_DATA_WRAPPER -> FOREIGN_DATA_WRAPPER;
            case FOREIGN_SERVER -> FOREIGN_SERVER;
            case TRIGGER -> TRIGGER;
            case RULE -> RULE;
            case EVENT -> EVENT;
        };
    }

    /** Whether the statement belongs to another object of the file, which {@link RenderedObject#parent()} names. */
    public boolean ownedByAnother()
    {
        return switch (this) {
            case SCHEMA, TYPE, DOMAIN, SEQUENCE, TABLE, FUNCTION, PROCEDURE, VIEW, MATERIALIZED_VIEW, EXTENSION, FOREIGN_DATA_WRAPPER, FOREIGN_SERVER, EVENT -> false;
            case TRIGGER, RULE, CONSTRAINT, FOREIGN_KEY, SEQUENCE_OWNER, INDEX, SEQUENCE_VALUE, POLICY, GRANT -> true;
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

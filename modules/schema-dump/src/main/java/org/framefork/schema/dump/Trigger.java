package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A trigger on a loaded table or view. Its name is unique only on its table on PostgreSQL, and in its schema on MySQL. On PostgreSQL, the loader leaves out
 * the triggers that the database makes itself, such as the ones of foreign keys, and the ones a partition gets from its partitioned table, unless such a one
 * fires otherwise than the one it was made from.
 *
 * @param name the table's schema and the trigger's name
 * @param table the table or view it is on
 * @param definition on PostgreSQL, its {@code CREATE TRIGGER} or {@code CREATE CONSTRAINT TRIGGER} statement as {@code pg_get_triggerdef} prints it, which
 *     leaves out the schema of a table or function on the connection's {@code search_path}; on MySQL, the statement {@code SHOW CREATE TRIGGER} prints,
 *     untouched, in the trigger's {@link #sqlMode()}, which names neither the trigger's nor the table's schema
 * @param state when it fires
 * @param constraint whether it is a constraint trigger
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param clonedFrom for a trigger that a partition got from the trigger of its partitioned table, the table at the top of the partitions, which holds the
 *     trigger that the file creates; null for any other trigger. The loader reads such a trigger only when it fires otherwise than the one it was made from.
 *     It carries only a state: its {@link #definition()} is the database's own copy, which a file must not execute, as the trigger at the top creates it;
 *     see {@link #onlyState()}.
 * @param action when a MySQL trigger fires, or null on PostgreSQL
 * @param definer the account a MySQL trigger runs as, as {@code user@host} the way {@code information_schema.TRIGGERS} prints it; null on PostgreSQL
 * @param sqlMode the SQL mode a MySQL trigger was created in, as {@code SHOW CREATE TRIGGER} prints it; null on PostgreSQL
 */
public record Trigger(ObjectName name, ObjectName table, String definition, FiringState state, boolean constraint, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn, @Nullable ObjectName clonedFrom, @Nullable Action action, @Nullable String definer, @Nullable String sqlMode) implements DatabaseObject
{

    /** A PostgreSQL trigger. */
    public Trigger(ObjectName name, ObjectName table, String definition, FiringState state, boolean constraint, @Nullable String comment, boolean dependency,
        List<Reference> dependsOn, @Nullable ObjectName clonedFrom)
    {
        this(name, table, definition, state, constraint, comment, dependency, dependsOn, clonedFrom, null, null, null);
    }

    /** A trigger that no partitioned table gave its table. */
    public Trigger(ObjectName name, ObjectName table, String definition, FiringState state, boolean constraint, @Nullable String comment, boolean dependency,
        List<Reference> dependsOn)
    {
        this(name, table, definition, state, constraint, comment, dependency, dependsOn, null);
    }

    public Trigger
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TRIGGER;
    }

    /** Whether the trigger is a partition's copy of its partitioned table's one, which carries only its own state, see {@link #clonedFrom()}. */
    public boolean onlyState()
    {
        return clonedFrom != null;
    }

    /**
     * When a MySQL trigger fires.
     *
     * @param timing {@code BEFORE} or {@code AFTER}
     * @param event {@code INSERT}, {@code UPDATE} or {@code DELETE}
     * @param order its place among the triggers of its table, timing and event, counted from 1, in which they fire and in which a file creates them
     */
    public record Action(String timing, String event, int order)
    {
    }

    /** When a PostgreSQL trigger or rule fires, by the session's {@code session_replication_role}. */
    public enum FiringState
    {
        /** In the roles {@code origin} and {@code local}: the default. */
        ENABLED,
        /** Never. */
        DISABLED,
        /** In the role {@code replica} only. */
        REPLICA,
        /** In every role. */
        ALWAYS,
    }
}

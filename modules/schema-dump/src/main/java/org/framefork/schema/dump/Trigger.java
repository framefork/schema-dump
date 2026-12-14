package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A trigger on a loaded table or view. Its name is unique only on its table. The loader leaves out the triggers that the database makes itself, such as the
 * ones of foreign keys, and the ones a partition gets from its partitioned table.
 *
 * @param name the table's schema and the trigger's name
 * @param table the table or view it is on
 * @param definition its {@code CREATE TRIGGER} or {@code CREATE CONSTRAINT TRIGGER} statement as PostgreSQL's {@code pg_get_triggerdef} prints it, which
 *     leaves out the schema of a table or function on the connection's {@code search_path}
 * @param state when it fires
 * @param constraint whether it is a constraint trigger
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record Trigger(ObjectName name, ObjectName table, String definition, FiringState state, boolean constraint, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn) implements DatabaseObject
{

    public Trigger
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TRIGGER;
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

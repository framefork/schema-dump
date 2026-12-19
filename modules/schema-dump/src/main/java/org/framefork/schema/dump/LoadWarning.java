package org.framefork.schema.dump;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Something the loader could not read in full, and loaded without: the load goes on, and the model may lack what the message names. The loader hands each
 * warning to {@link LoadOptions#warnings()}, which logs it by default.
 *
 * @param kind what the warning is about, for a caller that tells warnings apart without reading the message
 * @param schema the schema that the warning is about, as the catalog stores its name, or null when it is about no single schema, as for
 *     {@link Kind#MISSING_GLOBAL_SELECT_PRIVILEGE}
 * @param objectKind the kind of {@code object}, such as a table or a function that a view needs, or null exactly when {@code object} is null
 * @param object the object that the warning is about, or null when it is about a whole schema or about none: the object that the model leaves out for
 *     {@link Kind#HIDDEN_DEPENDENCY}, {@link Kind#HIDDEN_TRIGGER} and {@link Kind#HIDDEN_EVENT}, and null for the other kinds
 * @param message the warning, with what the model may lack and the privilege that would show it, for a person to read; its wording may change
 */
public record LoadWarning(Kind kind, @Nullable String schema, @Nullable ObjectKind objectKind, @Nullable ObjectName object, String message)
{

    /** @throws IllegalArgumentException when only one of {@code objectKind} and {@code object} is null */
    public LoadWarning
    {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(message, "message");
        if ((objectKind == null) != (object == null)) {
            throw new IllegalArgumentException("The object kind and the object are null together or not at all: " + objectKind + ", " + object);
        }
    }

    /** What a warning is about. A later version may add kinds. */
    public enum Kind
    {
        /**
         * An object that a loaded object needs does not exist, or MySQL does not show it to the user, so the model leaves it out; the reference to it
         * stays. A view whose table was dropped gives this warning even to a user with every privilege.
         */
        HIDDEN_DEPENDENCY,
        /** MySQL listed a trigger, but does not show the user its definition, so the model leaves it out. Consistent grants should not lead here. */
        HIDDEN_TRIGGER,
        /** MySQL listed an event, but does not show the user its definition, so the model leaves it out. Consistent grants should not lead here. */
        HIDDEN_EVENT,
        /** {@code SHOW GRANTS} does not confirm the MySQL {@code TRIGGER} privilege on a schema, so the model may lack some of its triggers. */
        MISSING_TRIGGER_PRIVILEGE,
        /** {@code SHOW GRANTS} does not confirm the MySQL {@code EVENT} privilege on a schema, so the model may lack some of its events. */
        MISSING_EVENT_PRIVILEGE,
        /**
         * {@code SHOW GRANTS} does not confirm the global MySQL {@code SELECT} privilege, so the model may lack the objects of other schemas that a view's
         * select reads.
         */
        MISSING_GLOBAL_SELECT_PRIVILEGE,
        /**
         * {@code SHOW GRANTS} confirms none of the MySQL privileges that show the user every routine of a schema, {@code EXECUTE}, {@code CREATE ROUTINE}
         * or {@code ALTER ROUTINE} on it or globally, or the global {@code SHOW_ROUTINE} or {@code SELECT}, so the model may lack some of its functions and
         * procedures. A grant on single routines does not count.
         */
        MISSING_ROUTINE_PRIVILEGE,
    }
}

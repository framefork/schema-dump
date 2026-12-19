package org.framefork.schema.dump;

import java.io.Serial;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/**
 * {@link SchemaLoader} stopped because the user may not read the definitions of objects that the load options select, and
 * {@link LoadOptions#unreadableDefinitions()} is {@link UnreadableDefinitionMode#FAIL}. Only MySQL hides definitions. The message names each object with the
 * privilege it lacks, for a person to read; {@link #unreadableDefinitions()} holds the same, for a caller that rewrites the advice.
 *
 * <p>It extends {@link SQLException}, so code that catches that one catches this one too.
 */
public final class UnreadableDefinitionsException extends SQLException
{

    @Serial
    private static final long serialVersionUID = 1L;

    /** Not serialized: the names of the model are not serializable. */
    private final transient List<UnreadableDefinition> unreadableDefinitions;

    /** @param unreadableDefinitions the objects that made the load fail, see {@link #unreadableDefinitions()} */
    public UnreadableDefinitionsException(String message, List<UnreadableDefinition> unreadableDefinitions)
    {
        super(message);
        this.unreadableDefinitions = List.copyOf(unreadableDefinitions);
    }

    /** The objects whose definitions the user may not read, in the order that the message names them. It is empty after the exception was deserialized. */
    public List<UnreadableDefinition> unreadableDefinitions()
    {
        return unreadableDefinitions == null ? List.of() : unreadableDefinitions;
    }

    /**
     * An object whose definition the user may not read.
     *
     * @param name the object's schema and name
     * @param kind what the object is
     * @param missingPrivileges the privileges that would show the user the definition, as {@code SHOW GRANTS} spells them, such as {@code SHOW VIEW} or
     *     {@code SHOW_ROUTINE}; empty when the loader does not know one
     */
    public record UnreadableDefinition(ObjectName name, ObjectKind kind, List<String> missingPrivileges)
    {

        public UnreadableDefinition
        {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(kind, "kind");
            missingPrivileges = List.copyOf(missingPrivileges);
        }
    }
}

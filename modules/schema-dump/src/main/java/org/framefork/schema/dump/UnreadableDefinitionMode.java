package org.framefork.schema.dump;

/**
 * What {@link SchemaLoader} does with an object whose definition the connection's user may not read, such as a MySQL view without the {@code SHOW VIEW}
 * privilege or a MySQL routine without {@code SHOW_ROUTINE}. PostgreSQL shows every definition to any role that can connect, so there this changes
 * nothing.
 */
public enum UnreadableDefinitionMode
{

    /** The load fails with {@link UnreadableDefinitionsException}, which names each such object with the privilege it lacks. */
    FAIL,

    /**
     * The model holds such an object with its signature only: {@link DatabaseObject#definitionReadable()} is false. The renderer can write its signature,
     * and fails when the options ask for its code.
     */
    SIGNATURES,
}

package org.framefork.schema.dump;

/** What a MySQL view's {@code CREATE VIEW} says of the account its select runs as, the {@code DEFINER=user@host} that {@code SHOW CREATE VIEW} prints. */
public enum DefinerMode
{

    /** As the database prints it. The file then loads only for a user who may create objects for that account. */
    KEEP,

    /** Left out, so the view runs as whoever loads the file, and the file does not depend on who created the view. */
    STRIP,
}

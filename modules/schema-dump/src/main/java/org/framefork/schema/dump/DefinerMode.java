package org.framefork.schema.dump;

/**
 * What the statement of a MySQL view, routine, trigger or event says of the account it runs as, the {@code DEFINER=user@host} that the database keeps.
 * {@code SQL SECURITY INVOKER} objects run as their caller, but MySQL keeps their definer too.
 */
public enum DefinerMode
{

    /**
     * As the database keeps it. The file then loads only for a user who may create objects for that account, and the objects run only where the account
     * exists.
     */
    KEEP,

    /** Left out, so the object runs as whoever loads the file, and the file does not depend on who created the object. */
    STRIP,

    /** Replaced by one account for every object, see {@link RenderOptions.Builder#definer(DefinerMode, String)}, such as the user of a test database. */
    REWRITE,
}

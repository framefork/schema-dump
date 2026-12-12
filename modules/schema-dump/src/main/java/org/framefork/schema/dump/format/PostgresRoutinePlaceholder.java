package org.framefork.schema.dump.format;

/**
 * What stands for the body of a PostgreSQL function or procedure when the file holds only signatures of routines: the part of the statement after the
 * declaration. Calling the routine fails.
 */
public final class PostgresRoutinePlaceholder
{

    /** The message that calling a routine with the {@link #PLPGSQL} placeholder fails with. */
    public static final String MESSAGE = "body not dumped";

    /** The placeholder in PL/pgSQL, which raises {@link #MESSAGE}. */
    public static final String PLPGSQL = " LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION '" + MESSAGE + "'; END$$";

    /**
     * The placeholder for the signatures that PL/pgSQL refuses. PostgreSQL does not check the parameters of an internal function, and this one, the input
     * function of the type {@code "any"}, fails whatever it is called with. Loading it takes a superuser, as it did to create a function of most such signatures.
     */
    public static final String INTERNAL = " LANGUAGE internal AS $$any_in$$";

    private PostgresRoutinePlaceholder()
    {
    }

    /** Whether what follows the declaration of a routine is a placeholder. */
    public static boolean isPlaceholder(String code)
    {
        return code.equals(PLPGSQL) || code.equals(INTERNAL);
    }
}

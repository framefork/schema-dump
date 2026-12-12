package org.framefork.schema.dump;

/**
 * How much of the code of views or routines a rendered file holds. {@link RenderOptions#views()} sets it for views and materialized views,
 * {@link RenderOptions#routines()} for functions, procedures and aggregates.
 *
 * <p>Code is what the author wrote between the object's signature and its end: a routine's body, a view's select.
 */
public enum CodeMode
{

    /** The file leaves the objects out. */
    NONE,

    /**
     * The file holds the signature with a placeholder for the code. The statement loads without the objects the code uses, a routine's placeholder body
     * fails when the routine is called, a view's placeholder select returns no rows, and a change of the code alone does not change the statement.
     */
    SIGNATURES,

    /** The file holds the signature and the code, as the database prints it. */
    FULL,
}

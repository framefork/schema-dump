package org.framefork.schema.dump;

/**
 * Whether {@link SchemaLoader} sees the primary keys that MySQL generates for a table created without one while {@code sql_generate_invisible_primary_key}
 * is on: the invisible column {@code my_row_id} and its {@code PRIMARY KEY}. MySQL shows them in {@code SHOW CREATE TABLE} and {@code information_schema}
 * only while the session variable {@code show_gipk_in_create_table_and_information_schema} is on, and hides the table's {@code AUTO_INCREMENT} counter
 * with them. The loader reads every fact of a table in the same session, so the statement, the columns, the constraints and the indexes of the model
 * agree. PostgreSQL has no such keys, so there this changes nothing.
 *
 * <p>A file without the key creates the table without it, unless the server that loads the file has {@code sql_generate_invisible_primary_key} on and
 * generates it again. An invisible column that the table's own statement creates is no generated key: every mode shows it.
 */
public enum GeneratedInvisiblePrimaryKeyMode
{

    /**
     * The loader leaves the session variable as the connection has it, so the model shows the keys as the server shows them to its clients. The session
     * takes the variable's global value, which is on by default, unless the connection sets its own.
     */
    SERVER,

    /** The loader turns the session variable on while it loads and sets it back after, so the model holds the keys. */
    SHOW,

    /** The loader turns the session variable off while it loads and sets it back after, so the model holds none of the keys. */
    HIDE,
}

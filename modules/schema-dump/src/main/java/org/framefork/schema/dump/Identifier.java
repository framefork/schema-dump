package org.framefork.schema.dump;

/**
 * The name of something inside an object, such as a column, a constraint or an index.
 *
 * @param name the name as the catalog stores it
 * @param sql the name as an SQL identifier, quoted where the database needs it
 */
public record Identifier(String name, String sql)
{
}

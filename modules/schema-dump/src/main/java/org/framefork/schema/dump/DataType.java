package org.framefork.schema.dump;

import org.jspecify.annotations.Nullable;

/**
 * A data type as a column, a parameter, a result or the base of a domain uses it.
 *
 * @param sql the type in SQL, with the schema of a type outside the database's own schema of built-in types, with its arguments and with the dimensions
 *     of an array, such as {@code numeric(5,2)} or {@code app.state[]}
 * @param name the type itself as the catalog stores it; for an array, the array type, such as {@code pg_catalog._int4}
 * @param pseudo whether it is a pseudo-type, such as {@code void} or {@code record}
 * @param element the type of the elements of an array, or null when the type is no array
 */
public record DataType(String sql, ObjectName name, boolean pseudo, @Nullable ObjectName element)
{
}

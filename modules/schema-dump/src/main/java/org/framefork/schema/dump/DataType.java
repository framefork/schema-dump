package org.framefork.schema.dump;

import org.jspecify.annotations.Nullable;

/**
 * A data type as a column, a parameter, a result or the base of a domain uses it.
 *
 * @param sql the type in SQL, with the schema of a type outside the database's own schema of built-in types, with its arguments and with the dimensions
 *     of an array, such as {@code numeric(5,2)} or {@code app.state[]}. On MySQL, the type as {@code information_schema} spells it, such as
 *     {@code bigint unsigned} or {@code enum('A','B')}, without its character set and collation.
 * @param name the type itself as the catalog stores it; for an array, the array type, such as {@code pg_catalog._int4}. MySQL has no schemas of types, so
 *     there the schema is empty and the name is the bare type, such as {@code bigint}.
 * @param pseudo whether it is a pseudo-type, such as {@code void} or {@code record}
 * @param element the type of the elements of an array, or null when the type is no array
 * @param characterSet the character set of a text type on MySQL, or null
 * @param collation the collation of a text type on MySQL, or null
 */
public record DataType(String sql, ObjectName name, boolean pseudo, @Nullable ObjectName element, @Nullable String characterSet, @Nullable String collation)
{

    /** A type without a character set and collation, as every PostgreSQL type is. */
    public DataType(String sql, ObjectName name, boolean pseudo, @Nullable ObjectName element)
    {
        this(sql, name, pseudo, element, null, null);
    }
}

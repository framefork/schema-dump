package org.framefork.schema.dump;

import org.jspecify.annotations.Nullable;

/**
 * A column of a table or view, or an attribute of a composite type.
 *
 * @param name the column's name
 * @param type its data type
 * @param collation its collation in SQL, with its schema, when it is not the collation of its type; null otherwise. Null on MySQL, where
 *     {@link DataType#collation()} holds it.
 * @param identity whether it is an identity column, and which kind
 * @param generation whether its value is generated from other columns, and how it is kept
 * @param notNull whether it has a {@code NOT NULL} constraint
 * @param defaultValue its default as the database prints it, or null; a generated column has none. On MySQL, the value as {@code information_schema}
 *     stores it, without quotes.
 * @param generationExpression the expression it is generated from as the database prints it, or null when it is not generated
 * @param comment its comment, or null
 */
public record Column(Identifier name, DataType type, @Nullable String collation, Identity identity, Generation generation, boolean notNull, @Nullable String defaultValue,
    @Nullable String generationExpression, @Nullable String comment)
{

    /** Whether a column is an identity column. */
    public enum Identity
    {
        NONE,
        ALWAYS,
        BY_DEFAULT,
    }

    /** Whether a column is generated from others, and whether the database stores its value or computes it when read. */
    public enum Generation
    {
        NONE,
        STORED,
        VIRTUAL,
    }
}

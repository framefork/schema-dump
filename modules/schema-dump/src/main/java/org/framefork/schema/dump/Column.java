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
 * @param generationExpression the expression it is generated from as the database prints it, or null when it is not generated. On MySQL, as
 *     {@code information_schema} keeps it, which writes the character set introducers of its strings as they were when the column was created, where
 *     {@code SHOW CREATE TABLE} writes the table's
 * @param comment its comment, or null
 * @param identitySequence the sequence of a PostgreSQL identity column, with its options; null for any other column and on MySQL
 * @param local whether a PostgreSQL table defines the column itself, and not only inherits it from a parent; true for any other column
 * @param notNullConstraint the {@code NOT NULL} constraint of a PostgreSQL 18 table's column, which has a name; null without one, and before PostgreSQL 18
 * @param invisible whether a MySQL column is {@code INVISIBLE}, so {@code SELECT *} leaves it out, as the generated invisible primary key {@code my_row_id} is
 * @param autoIncrement whether a MySQL column is {@code AUTO_INCREMENT}
 * @param onUpdate the expression that a MySQL column takes on every update, {@code ON UPDATE}, such as {@code CURRENT_TIMESTAMP(3)}, or null
 * @param defaultExpression whether a MySQL column's {@link #defaultValue()} is an expression, such as {@code CURRENT_TIMESTAMP(6)} or {@code uuid()}, and
 *     not a literal value; false on PostgreSQL, whose default is always the expression as the database prints it
 */
public record Column(Identifier name, DataType type, @Nullable String collation, Identity identity, Generation generation, boolean notNull, @Nullable String defaultValue,
    @Nullable String generationExpression, @Nullable String comment, @Nullable IdentitySequence identitySequence, boolean local, @Nullable NotNullConstraint notNullConstraint,
    boolean invisible, boolean autoIncrement, @Nullable String onUpdate, boolean defaultExpression)
{

    /** A column without the facts that only MySQL has. */
    public Column(Identifier name, DataType type, @Nullable String collation, Identity identity, Generation generation, boolean notNull, @Nullable String defaultValue,
        @Nullable String generationExpression, @Nullable String comment, @Nullable IdentitySequence identitySequence, boolean local, @Nullable NotNullConstraint notNullConstraint)
    {
        this(name, type, collation, identity, generation, notNull, defaultValue, generationExpression, comment, identitySequence, local, notNullConstraint, false, false, null,
            false);
    }

    /** A column that is not an identity column with its sequence, that its table defines itself, without a named {@code NOT NULL} constraint. */
    public Column(Identifier name, DataType type, @Nullable String collation, Identity identity, Generation generation, boolean notNull, @Nullable String defaultValue,
        @Nullable String generationExpression, @Nullable String comment)
    {
        this(name, type, collation, identity, generation, notNull, defaultValue, generationExpression, comment, null, true, null);
    }

    /**
     * The sequence of an identity column.
     *
     * @param name the sequence's schema and name
     * @param start its start value
     * @param increment its increment
     * @param minValue its minimum value
     * @param maxValue its maximum value
     * @param cache how many values a session takes at once
     * @param cycle whether it starts again when it reaches the end
     * @param dataType the type of its values, which is the column's type unless the sequence was altered
     * @param lastValue the value it last gave, or its start value before it gave one; null when the loader may not read it
     * @param called whether it gave {@link #lastValue()}, so its next value follows it
     * @param access its owner, which is always its table's, and its privileges, see {@link Access}; null for a model built without them
     */
    public record IdentitySequence(ObjectName name, long start, long increment, long minValue, long maxValue, long cache, boolean cycle, DataType dataType,
        @Nullable Long lastValue, boolean called, @Nullable Access access)
    {

        /** Without its access. */
        public IdentitySequence(ObjectName name, long start, long increment, long minValue, long maxValue, long cache, boolean cycle, DataType dataType,
            @Nullable Long lastValue, boolean called)
        {
            this(name, start, increment, minValue, maxValue, cache, cycle, dataType, lastValue, called, null);
        }

        /** Without its value. */
        public IdentitySequence(ObjectName name, long start, long increment, long minValue, long maxValue, long cache, boolean cycle, DataType dataType)
        {
            this(name, start, increment, minValue, maxValue, cache, cycle, dataType, null, false);
        }
    }

    /**
     * The {@code NOT NULL} constraint of a column, which has a name in PostgreSQL 18.
     *
     * @param name the constraint's name
     * @param noInherit whether the children of the table do not get it
     * @param validated whether the database checked it against the rows; false for one added {@code NOT VALID}
     * @param local whether the table defines it itself, and not only inherits it
     */
    public record NotNullConstraint(Identifier name, boolean noInherit, boolean validated, boolean local)
    {
    }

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

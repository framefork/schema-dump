package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An index of a table or a materialized view that no constraint owns; on MySQL, every index of a table.
 *
 * @param name the index's name
 * @param definition the {@code CREATE INDEX} statement as the database prints it; on MySQL, the index as {@code SHOW CREATE TABLE} writes it among the
 *     columns, such as {@code KEY `orders_note_prefix` (`note`(20))}, without its type, visibility and comment
 * @param dependsOn the objects that the index uses, such as the functions of its expressions, as {@link DatabaseObject#dependsOn()} records them; its
 *     table's {@code dependsOn} holds them too
 * @param parent the index of the partitioned table that this index of a partition is attached to, in the partitioned table's schema, or null
 * @param parts the columns and expressions of a MySQL index, in their order; empty on PostgreSQL
 * @param unique whether a MySQL index is unique, as the index of a primary key or unique constraint is; false on PostgreSQL
 * @param method how a MySQL index is kept, such as {@code BTREE}, {@code FULLTEXT} or {@code SPATIAL}; null on PostgreSQL
 * @param visible whether the MySQL optimizer uses the index; true on PostgreSQL
 * @param comment the comment of a MySQL index, or null
 */
public record Index(Identifier name, String definition, List<Reference> dependsOn, @Nullable Identifier parent, List<Part> parts, boolean unique, @Nullable String method,
    boolean visible, @Nullable String comment)
{

    public Index
    {
        dependsOn = List.copyOf(dependsOn);
        parts = List.copyOf(parts);
    }

    /** An index without the facts that only MySQL has. */
    public Index(Identifier name, String definition, List<Reference> dependsOn, @Nullable Identifier parent)
    {
        this(name, definition, dependsOn, parent, List.of(), false, null, true, null);
    }

    /** An index that uses no other object and is attached to no other index. */
    public Index(Identifier name, String definition)
    {
        this(name, definition, List.of(), null);
    }

    /**
     * One part of a MySQL index: a column, maybe only a prefix of it, or an expression.
     *
     * @param column the column, or null for an expression
     * @param expression the expression as {@code information_schema.STATISTICS} prints it, or null for a column
     * @param prefix how many characters or bytes of the column the index holds, or null for all of it
     * @param descending whether the index sorts the part in descending order
     */
    public record Part(@Nullable Identifier column, @Nullable String expression, @Nullable Integer prefix, boolean descending)
    {
    }
}

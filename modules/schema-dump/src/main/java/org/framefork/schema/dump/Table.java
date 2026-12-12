package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A table: an ordinary, partitioned or foreign one.
 *
 * @param name the table's schema and name
 * @param type what kind of table it is
 * @param unlogged whether the database writes no write-ahead log for it
 * @param partition whether it is a partition of another table, the first of its {@link #parents()}
 * @param partitionBound the bound of a partition as the database prints it, such as {@code FOR VALUES FROM (1) TO (10)}, or null
 * @param partitionKey the partition key of a partitioned table as the database prints it, such as {@code RANGE (day)}, or null
 * @param server the foreign server of a foreign table, or null
 * @param columns its columns, in their order
 * @param constraints its primary key, unique, exclusion and foreign key constraints and checks, in that order and then by name
 * @param indexes the indexes that no constraint owns, by name
 * @param parents the tables it inherits from or is a partition of, in their order
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record Table(ObjectName name, Type type, boolean unlogged, boolean partition, @Nullable String partitionBound, @Nullable String partitionKey, @Nullable Identifier server,
    List<Column> columns, List<Constraint> constraints, List<Index> indexes, List<ObjectName> parents, @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    implements DatabaseObject
{

    public Table
    {
        columns = List.copyOf(columns);
        constraints = List.copyOf(constraints);
        indexes = List.copyOf(indexes);
        parents = List.copyOf(parents);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TABLE;
    }

    /** What kind of table a table is. */
    public enum Type
    {
        ORDINARY,
        PARTITIONED,
        FOREIGN,
    }

    /**
     * A constraint of a table.
     *
     * @param name the constraint's name
     * @param type what kind of constraint it is
     * @param definition the constraint as the database prints it, such as {@code PRIMARY KEY (id)}. A foreign key names the table it references
     *     without its schema when that is on the connection's {@code search_path}.
     * @param referencedTable the table a foreign key references, or null for another constraint
     * @param referencedTableInDefinition the referenced table as {@link #definition()} names it, or null for another constraint
     * @param index the index the constraint uses: its own one, or for a foreign key the unique index of the referenced table; null when there is none
     * @param matchingUniqueIndexes for a foreign key, how many unique indexes of the referenced table cover exactly its referenced columns
     * @param implicit whether the database made the constraint out of one of a partitioned table, and no statement creates it
     */
    public record Constraint(Identifier name, ConstraintType type, String definition, @Nullable ObjectName referencedTable, @Nullable String referencedTableInDefinition,
        @Nullable Identifier index, int matchingUniqueIndexes, boolean implicit)
    {
    }

    /** What a constraint of a table is. */
    public enum ConstraintType
    {
        PRIMARY_KEY,
        UNIQUE,
        EXCLUSION,
        FOREIGN_KEY,
        CHECK,
    }
}

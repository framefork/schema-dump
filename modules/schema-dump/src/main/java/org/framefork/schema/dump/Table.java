package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A table: an ordinary, partitioned or foreign one.
 *
 * <p>On MySQL, the loader reads the statement that {@code SHOW CREATE TABLE} prints and the facts of its table options; the columns, constraints, indexes
 * and parents are empty, as the statement holds them. The {@link #type()} is {@link Type#PARTITIONED} for a partitioned table and {@link Type#ORDINARY}
 * otherwise; {@link #partition()} is false and {@link #partitionBound()} and {@link #partitionKey()} are null, as the statement holds the partitioning.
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
 * @param indexes the indexes that no constraint owns, by name; on MySQL every index, also the ones of the primary key and the unique constraints, which
 *     {@link Constraint#index()} names, the primary key's first, then by name
 * @param parents the tables it inherits from or is a partition of, in their order
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param showCreate the statement that MySQL's {@code SHOW CREATE TABLE} prints, untouched; null on PostgreSQL
 * @param autoIncrement the next value of the {@code AUTO_INCREMENT} column, from the {@code AUTO_INCREMENT=} option of {@link #showCreate()}, or null when
 *     it has none. It is unsigned: a counter above {@link Long#MAX_VALUE}, of a {@code bigint unsigned} column, is negative here; read it with
 *     {@link Long#toUnsignedString(long)}.
 * @param options the other options that {@link #showCreate()} has after the closing parenthesis of its columns, in their order; empty on PostgreSQL. The list
 *     is best-effort: it leaves out the options in version comments, such as {@code /*!50100 TABLESPACE `t` *}{@code /}.
 * @param ofType the composite type of a PostgreSQL typed table, created with {@code OF}, which gives it its columns; null for any other table
 * @param foreignOptions the options of a PostgreSQL foreign table, such as the {@code table_name} it reads, in their order; empty for any other table. The
 *     options of its columns are not loaded.
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 * @param rowSecurity whether PostgreSQL enforces row-level security on the table, its {@code ENABLE ROW LEVEL SECURITY}
 * @param forceRowSecurity whether it enforces it on the table's owner too, its {@code FORCE ROW LEVEL SECURITY}
 * @param policies the row-level security policies of a PostgreSQL table, by name
 */
public record Table(ObjectName name, Type type, boolean unlogged, boolean partition, @Nullable String partitionBound, @Nullable String partitionKey, @Nullable Identifier server,
    List<Column> columns, List<Constraint> constraints, List<Index> indexes, List<ObjectName> parents, @Nullable String comment, boolean dependency, List<Reference> dependsOn,
    @Nullable String showCreate, @Nullable Long autoIncrement, List<Option> options, @Nullable ObjectName ofType, List<CatalogOption> foreignOptions, @Nullable Access access, boolean rowSecurity,
    boolean forceRowSecurity, List<Policy> policies) implements DatabaseObject
{

    /** Without access, rowSecurity, forceRowSecurity, policies. */
    public Table(ObjectName name, Type type, boolean unlogged, boolean partition, @Nullable String partitionBound, @Nullable String partitionKey, @Nullable Identifier server, List<Column> columns,
        List<Constraint> constraints, List<Index> indexes, List<ObjectName> parents, @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable String showCreate,
        @Nullable Long autoIncrement, List<Option> options, @Nullable ObjectName ofType, List<CatalogOption> foreignOptions)
    {
        this(name, type, unlogged, partition, partitionBound, partitionKey, server, columns, constraints, indexes, parents, comment, dependency, dependsOn, showCreate, autoIncrement, options, ofType,
            foreignOptions, null, false, false, List.of());
    }

    /** A table that is not a typed table. */
    public Table(ObjectName name, Type type, boolean unlogged, boolean partition, @Nullable String partitionBound, @Nullable String partitionKey, @Nullable Identifier server,
        List<Column> columns, List<Constraint> constraints, List<Index> indexes, List<ObjectName> parents, @Nullable String comment, boolean dependency, List<Reference> dependsOn,
        @Nullable String showCreate, @Nullable Long autoIncrement, List<Option> options)
    {
        this(name, type, unlogged, partition, partitionBound, partitionKey, server, columns, constraints, indexes, parents, comment, dependency, dependsOn, showCreate, autoIncrement,
            options, null, List.of());
    }

    public Table
    {
        columns = List.copyOf(columns);
        constraints = List.copyOf(constraints);
        indexes = List.copyOf(indexes);
        parents = List.copyOf(parents);
        dependsOn = List.copyOf(dependsOn);
        options = List.copyOf(options);
        foreignOptions = List.copyOf(foreignOptions);
        policies = List.copyOf(policies);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TABLE;
    }

    /**
     * A MySQL table option, such as {@code ENGINE=InnoDB}.
     *
     * @param name the option's name in upper case, such as {@code ENGINE} or {@code DEFAULT CHARSET}
     * @param value its value as the statement has it, a string with its quotes, such as {@code 'one row per order'}
     */
    public record Option(String name, String value)
    {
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
     *     without its schema when that is on the connection's {@code search_path}. On MySQL, the constraint as the loader writes it from
     *     {@code information_schema}, such as {@code FOREIGN KEY (`order_id`) REFERENCES `app`.`orders` (`id`) ON DELETE CASCADE}, or
     *     {@code CHECK ((`quantity` > 0)) NOT ENFORCED}, with the referenced table's schema.
     * @param referencedTable the table a foreign key references, or null for another constraint
     * @param referencedTableInDefinition the referenced table as {@link #definition()} names it, or null for another constraint
     * @param index the index the constraint uses: its own one, or for a foreign key the unique index of the referenced table; null when there is none
     * @param matchingUniqueIndexes for a PostgreSQL foreign key, how many unique indexes of the referenced table cover exactly its referenced columns; 0 on
     *     MySQL
     * @param implicit whether the database made the constraint out of one of a partitioned table, and no statement creates it
     * @param local whether the table defines the constraint itself, and not only inherits it from a parent
     * @param validated whether the database checked it against the rows; false for one added {@code NOT VALID}
     * @param fromParentTable whether the database made it when the table became a partition, out of a constraint of the partitioned table
     * @param dependsOn the objects that the constraint uses, such as the functions of a check or the table a foreign key references, as
     *     {@link DatabaseObject#dependsOn()} records them; its table's {@code dependsOn} holds them too
     * @param columns the columns of a MySQL primary key, unique constraint or foreign key, in their order; empty for a check and on PostgreSQL
     * @param referencedColumns the columns of the referenced table that a MySQL foreign key's {@link #columns()} reference, in the same order; empty for
     *     another constraint and on PostgreSQL
     */
    public record Constraint(Identifier name, ConstraintType type, String definition, @Nullable ObjectName referencedTable, @Nullable String referencedTableInDefinition,
        @Nullable Identifier index, int matchingUniqueIndexes, boolean implicit, boolean local, boolean validated, boolean fromParentTable, List<Reference> dependsOn,
        List<Identifier> columns, List<Identifier> referencedColumns)
    {

        public Constraint
        {
            dependsOn = List.copyOf(dependsOn);
            columns = List.copyOf(columns);
            referencedColumns = List.copyOf(referencedColumns);
        }

        /** A constraint without its column lists, as on PostgreSQL. */
        public Constraint(Identifier name, ConstraintType type, String definition, @Nullable ObjectName referencedTable, @Nullable String referencedTableInDefinition,
            @Nullable Identifier index, int matchingUniqueIndexes, boolean implicit, boolean local, boolean validated, boolean fromParentTable, List<Reference> dependsOn)
        {
            this(name, type, definition, referencedTable, referencedTableInDefinition, index, matchingUniqueIndexes, implicit, local, validated, fromParentTable, dependsOn,
                List.of(), List.of());
        }

        /** A constraint that uses no object besides its table. */
        public Constraint(Identifier name, ConstraintType type, String definition, @Nullable ObjectName referencedTable, @Nullable String referencedTableInDefinition,
            @Nullable Identifier index, int matchingUniqueIndexes, boolean implicit, boolean local, boolean validated, boolean fromParentTable)
        {
            this(name, type, definition, referencedTable, referencedTableInDefinition, index, matchingUniqueIndexes, implicit, local, validated, fromParentTable, List.of());
        }

        /** A constraint that the table defines itself and the database validated. */
        public Constraint(Identifier name, ConstraintType type, String definition, @Nullable ObjectName referencedTable, @Nullable String referencedTableInDefinition,
            @Nullable Identifier index, int matchingUniqueIndexes, boolean implicit)
        {
            this(name, type, definition, referencedTable, referencedTableInDefinition, index, matchingUniqueIndexes, implicit, true, true, false);
        }
    }

    /**
     * A row-level security policy of a PostgreSQL table.
     *
     * @param name the policy's name
     * @param permissive whether it is permissive, so any permissive policy lets a row through; false for a restrictive one, which every row must pass
     * @param command the command it applies to: {@code ALL}, {@code SELECT}, {@code INSERT}, {@code UPDATE} or {@code DELETE}
     * @param roles the roles it applies to, or {@code PUBLIC}, as SQL identifiers
     * @param using the expression rows must pass to be seen, as the database prints it, or null
     * @param withCheck the expression new rows must pass, as the database prints it, or null
     * @param dependsOn the objects that its expressions use, as {@link DatabaseObject#dependsOn()} records them; its table's {@code dependsOn} does not
     *     hold them, as a file creates the policy after everything else
     */
    public record Policy(Identifier name, boolean permissive, String command, List<String> roles, @Nullable String using, @Nullable String withCheck,
        List<Reference> dependsOn)
    {

        public Policy
        {
            roles = List.copyOf(roles);
            dependsOn = List.copyOf(dependsOn);
        }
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

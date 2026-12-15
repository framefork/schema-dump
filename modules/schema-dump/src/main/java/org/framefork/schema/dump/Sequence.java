package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A sequence that no identity column owns.
 *
 * @param name the sequence's schema and name
 * @param dataType the type of its values
 * @param start its start value
 * @param increment its increment
 * @param minValue its minimum value
 * @param maxValue its maximum value
 * @param cycle whether it starts again when it reaches the end
 * @param serialColumnTables derived from the column defaults, not read as such from the catalog: the tables and views in the loaded schemas with a column
 *     whose default takes this sequence's next value, by the name the database gives the sequence of a serial column, {@code <table>_<column>_seq}
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param cache how many values a session takes at once
 * @param ownedBy the column that owns it, so that dropping the column drops it, or null when it is free; read from the catalog, unlike
 *     {@link #serialColumnTables()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 * @param lastValue the value the sequence last gave, or its start value before it gave one; null when the loader may not read it
 * @param called whether the sequence gave {@link #lastValue()}, so its next value follows it; false before the first value
 */
public record Sequence(ObjectName name, DataType dataType, long start, long increment, long minValue, long maxValue, boolean cycle, List<ObjectName> serialColumnTables,
    @Nullable String comment, boolean dependency, List<Reference> dependsOn, long cache, @Nullable OwnedBy ownedBy, @Nullable Access access, @Nullable Long lastValue,
    boolean called) implements DatabaseObject
{

    /** Without access, lastValue, called. */
    public Sequence(ObjectName name, DataType dataType, long start, long increment, long minValue, long maxValue, boolean cycle, List<ObjectName> serialColumnTables, @Nullable String comment,
        boolean dependency, List<Reference> dependsOn, long cache, @Nullable OwnedBy ownedBy)
    {
        this(name, dataType, start, increment, minValue, maxValue, cycle, serialColumnTables, comment, dependency, dependsOn, cache, ownedBy, null, null, false);
    }

    /** A free sequence that takes one value at a time. */
    public Sequence(ObjectName name, DataType dataType, long start, long increment, long minValue, long maxValue, boolean cycle, List<ObjectName> serialColumnTables,
        @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    {
        this(name, dataType, start, increment, minValue, maxValue, cycle, serialColumnTables, comment, dependency, dependsOn, 1, null);
    }

    /**
     * The column that owns a sequence.
     *
     * @param table the column's table
     * @param column the column
     */
    public record OwnedBy(ObjectName table, Identifier column)
    {
    }

    public Sequence
    {
        serialColumnTables = List.copyOf(serialColumnTables);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.SEQUENCE;
    }
}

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
 */
public record Sequence(ObjectName name, DataType dataType, long start, long increment, long minValue, long maxValue, boolean cycle, List<ObjectName> serialColumnTables,
    @Nullable String comment, boolean dependency, List<Reference> dependsOn) implements DatabaseObject
{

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

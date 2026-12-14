package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A range type.
 *
 * @param name the type's schema and name
 * @param subtype the type of the range's bounds
 * @param multirange the multirange type that the database created with it
 * @param multirangeSelected derived from the load options, not read from the catalog: whether they select the multirange type, by its name in the range
 *     type's schema, where the database creates the multirange type's functions. A range type that only its multirange type needs is a
 *     {@link #dependency()}.
 * @param arrayType the array type of the range type
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record RangeType(ObjectName name, DataType subtype, ObjectName multirange, boolean multirangeSelected, ObjectName arrayType, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public RangeType(ObjectName name, DataType subtype, ObjectName multirange, boolean multirangeSelected, ObjectName arrayType, @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    {
        this(name, subtype, multirange, multirangeSelected, arrayType, comment, dependency, dependsOn, null);
    }

    public RangeType
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.TYPE;
    }
}

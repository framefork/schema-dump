package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One object of a {@link SchemaModel}, as the catalog describes it. It holds facts, never rendered text: {@link SchemaRenderer} decides what a file says
 * of it.
 */
public sealed interface DatabaseObject permits Schema, EnumType, CompositeType, RangeType, Domain, Sequence, Table, View, Routine, Extension, ForeignDataWrapper,
    ForeignServer, Trigger, Rule, Event
{

    /** The object's schema and name. */
    ObjectName name();

    /** What the object is. */
    ObjectKind kind();

    /** The object's comment, or null when it has none. */
    @Nullable String comment();

    /**
     * Whether the loader read the object only because a selected object needs it, along {@link #dependsOn()}, while the load options did not select it.
     */
    boolean dependency();

    /** Who owns the object and who may use it, or null when the model does not say: on MySQL, and for the kinds of objects that have no owner. */
    default @Nullable Access access()
    {
        return null;
    }

    /** Whether the loader could read the object's full definition, or only its signature. */
    default boolean definitionReadable()
    {
        return true;
    }

    /**
     * The objects that this one needs, each with its {@link Reference.Reason}. On PostgreSQL, the loader records the rows a function returns, the domains
     * that a column or a domain is of, and every use that the catalog's {@code pg_depend} records, also of objects that the model does not hold; a table's or
     * view's list holds what its indexes and constraints use too, which {@link Index#dependsOn()} and {@link Table.Constraint#dependsOn()} also hold. The
     * references of the first two reasons point to objects of the same model, unless the model was loaded with {@link DependencyLoadMode#IGNORE}, which
     * leaves the objects that only the selected ones need out of it. On MySQL, the loader records the tables and views that a view's select reads and the
     * functions of its own schema that it calls, the tables that a table's foreign keys reference, and a trigger's table.
     *
     * <p>{@link RenderOrder#LOAD} puts an object after the ones it needs. The dependency objects of {@link DependencyRenderMode} are the ones that the
     * reasons {@link Reference.Reason#ROW_TYPE}, {@link Reference.Reason#COLUMN_TYPE} and {@link Reference.Reason#BASE_TYPE} point to on PostgreSQL, and
     * {@link Reference.Reason#RELATION_USAGE} and {@link Reference.Reason#ROUTINE_USAGE} on MySQL, from the views of a file with the view mode
     * {@link CodeMode#FULL}.
     */
    default List<Reference> dependsOn()
    {
        return List.of();
    }
}

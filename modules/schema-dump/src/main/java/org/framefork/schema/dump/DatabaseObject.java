package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One object of a {@link SchemaModel}, as the catalog describes it. It holds facts, never rendered text: {@link SchemaRenderer} decides what a file says
 * of it.
 */
public sealed interface DatabaseObject permits Schema, EnumType, CompositeType, RangeType, Domain, Sequence, Table, View, Routine, Extension, ForeignDataWrapper,
    ForeignServer, Trigger, Rule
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

    /** Whether the loader could read the object's full definition, or only its signature. */
    default boolean definitionReadable()
    {
        return true;
    }

    /**
     * The objects of the model that this one needs, each with its {@link Reference.Reason}. The loader records the rows a function returns, and the domains
     * that a column or a domain is of. Every reference points to an object of the same model, unless the model was loaded with
     * {@link DependencyLoadMode#IGNORE}, which leaves the objects that only the selected ones need out of it. Other kinds of use, such as foreign keys or
     * the types of parameters, are not recorded.
     *
     * <p>{@link RenderOrder#LOAD} puts an object after the ones it needs. The dependency objects of {@link DependencyRenderMode} are the ones that the
     * reasons {@link Reference.Reason#ROW_TYPE}, {@link Reference.Reason#COLUMN_TYPE} and {@link Reference.Reason#BASE_TYPE} point to.
     */
    default List<Reference> dependsOn()
    {
        return List.of();
    }
}

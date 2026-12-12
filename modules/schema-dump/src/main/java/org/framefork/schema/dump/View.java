package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A view or a materialized view.
 *
 * @param name the view's schema and name
 * @param materialized whether it is a materialized view
 * @param columns its columns, in their order, with the types the database derived for them and the defaults set on the view
 * @param definition its select as the database prints it, or null when the loader could not read it
 * @param indexes the indexes of a materialized view, by name
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record View(ObjectName name, boolean materialized, List<Column> columns, @Nullable String definition, List<Index> indexes, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn) implements DatabaseObject
{

    public View
    {
        columns = List.copyOf(columns);
        indexes = List.copyOf(indexes);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return materialized ? ObjectKind.MATERIALIZED_VIEW : ObjectKind.VIEW;
    }

    @Override
    public boolean definitionReadable()
    {
        return definition != null;
    }
}

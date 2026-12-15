package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A view or a materialized view.
 *
 * @param name the view's schema and name
 * @param materialized whether it is a materialized view
 * @param columns its columns, in their order, with the types the database derived for them and the defaults set on the view
 * @param definition its select as the database prints it, or null when the loader could not read it. On MySQL, the select that
 *     {@code information_schema.VIEWS} stores, which qualifies every table with its schema.
 * @param indexes the indexes of a materialized view, by name
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param showCreate the statement that MySQL's {@code SHOW CREATE VIEW} prints, untouched, whose select leaves out the view's own schema; null on
 *     PostgreSQL, and null with the definition
 * @param definer the account a MySQL view runs its select as, {@code user@host} as {@code information_schema.VIEWS} prints it; null on PostgreSQL
 * @param options the options of a PostgreSQL view, such as {@code security_barrier}, or the storage parameters of a materialized view, in their order,
 *     without the check option
 * @param checkOption the check option of a view, or null when it has none
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record View(ObjectName name, boolean materialized, List<Column> columns, @Nullable String definition, List<Index> indexes, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn, @Nullable String showCreate, @Nullable String definer, List<CatalogOption> options, @Nullable CheckOption checkOption, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public View(ObjectName name, boolean materialized, List<Column> columns, @Nullable String definition, List<Index> indexes, @Nullable String comment, boolean dependency, List<Reference> dependsOn,
        @Nullable String showCreate, @Nullable String definer, List<CatalogOption> options, @Nullable CheckOption checkOption)
    {
        this(name, materialized, columns, definition, indexes, comment, dependency, dependsOn, showCreate, definer, options, checkOption, null);
    }

    public View
    {
        columns = List.copyOf(columns);
        indexes = List.copyOf(indexes);
        dependsOn = List.copyOf(dependsOn);
        options = List.copyOf(options);
    }

    /** A view without options and without a check option. */
    public View(ObjectName name, boolean materialized, List<Column> columns, @Nullable String definition, List<Index> indexes, @Nullable String comment, boolean dependency,
        List<Reference> dependsOn, @Nullable String showCreate, @Nullable String definer)
    {
        this(name, materialized, columns, definition, indexes, comment, dependency, dependsOn, showCreate, definer, List.of(), null);
    }

    /** Which rows a view with {@code WITH CHECK OPTION} lets an insert or update write. */
    public enum CheckOption
    {
        /** The rows that the view's own condition accepts. */
        LOCAL,
        /** The rows that the conditions of the view and of the views under it accept. */
        CASCADED,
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

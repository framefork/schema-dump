package org.framefork.schema.dump.internal.mysql;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DefinerMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.format.ColumnAnnotation;
import org.framefork.schema.dump.format.MySqlViewPlaceholder;
import org.framefork.schema.dump.internal.LoadEdges;
import org.framefork.schema.dump.internal.LoadEdges.ObjectStatement;
import org.framefork.schema.dump.internal.RenderedFile;
import org.framefork.schema.dump.internal.RenderedObject;
import org.jspecify.annotations.Nullable;

/**
 * Writes a MySQL {@link SchemaModel} as DDL, laid out by {@link RenderedFile}: the {@code SHOW CREATE TABLE} of every table, then the functions and
 * procedures, then the {@code SHOW CREATE VIEW} of every view, each with its name qualified by its schema.
 *
 * <p>{@link RenderOptions#stripAutoIncrement()} leaves the {@code AUTO_INCREMENT=n} option out of every {@code CREATE TABLE}, and
 * {@link RenderOptions#definer()} the {@code DEFINER=…} out of every {@code CREATE VIEW}, so a statement depends only on the schema. A view's
 * select is the one {@code information_schema.VIEWS} stores, which qualifies every table with its schema, where {@code SHOW CREATE VIEW} leaves out the
 * view's own schema. {@link RenderOptions#stripTableOptions()} leaves {@code ENGINE=}, {@code DEFAULT CHARSET=}, {@code COLLATE=} and {@code ROW_FORMAT=}
 * out of every {@code CREATE TABLE}; a {@code DEFAULT CHARSET=} that decides the length of text columns, such as {@code utf16}, stays.
 *
 * <p>With the view mode {@link CodeMode#SIGNATURES}, a {@link MySqlViewPlaceholder} stands for a view's select, and only the {@link ColumnAnnotation} lines
 * above it state its column types, so every view needs them. With {@link CodeMode#FULL}, the views that {@link RenderOptions#columnAnnotations()} accepts
 * get them. A routine is written by {@link MySqlRoutineRenderer}.
 *
 * <p>A MySQL model has no dependency objects, so {@link RenderOptions#dependencies()} changes nothing, and the column annotations are the only annotations.
 *
 * <p>Internal: {@link org.framefork.schema.dump.SchemaRenderer} is the API.
 */
public final class MySqlRenderer
{

    /** The definer of a view, in front of which only the algorithm stands. */
    private static final Pattern DEFINER = Pattern.compile("^(CREATE(?: ALGORITHM=\\w+)?) DEFINER=`(?:[^`]|``)*`@`(?:[^`]|``)*`");
    private static final Set<String> STRIPPED_TABLE_OPTIONS = Set.of("ENGINE", "DEFAULT CHARSET", "COLLATE", "ROW_FORMAT");

    private MySqlRenderer()
    {
    }

    /**
     * The file's content.
     *
     * @throws SchemaRenderException when the options or the model do not allow a file: the view mode {@link CodeMode#SIGNATURES} without the column
     *     annotations of a view, a view without columns in that mode, the mode {@link CodeMode#FULL} for a view or routine whose definition the model does
     *     not hold, or for a routine not written in SQL
     */
    public static String render(SchemaModel model, RenderOptions options)
    {
        List<ObjectStatement> result = new ArrayList<>();
        for (Table table : model.objects(Table.class)) {
            result.add(new ObjectStatement(table, table(table, options)));
        }
        if (options.views() != CodeMode.NONE) {
            for (View view : model.objects(View.class)) {
                result.add(new ObjectStatement(view, options.views() == CodeMode.SIGNATURES ? viewSignature(view, options) : view(view, options)));
            }
        }
        if (options.routines() != CodeMode.NONE) {
            String defaultCollation = commonCollation(model);
            for (Routine routine : model.objects(Routine.class)) {
                result.add(new ObjectStatement(routine, MySqlRoutineRenderer.render(routine, options.routines(), defaultCollation, options.mysqlProcedurePlaceholderMessage())));
            }
        }
        List<RenderedObject> statements = LoadEdges.withObjectEdges(Dialect.MYSQL, result);
        return RenderedFile.join(statements, options.order());
    }

    private static RenderedObject table(Table table, RenderOptions options)
    {
        String showCreate = table.showCreate();
        if (showCreate == null) {
            throw new SchemaRenderException("The MySQL table " + table.name() + " has no SHOW CREATE TABLE statement in the model, which the renderer writes");
        }
        String statement = qualify(options.stripAutoIncrement() ? withoutAutoIncrement(showCreate) : showCreate, table.name(), false);
        return RenderedObject.table(table.name().schema(), table.name().name(), options.stripTableOptions() ? stripTableOptions(statement) : statement);
    }

    /** A view with its select. */
    private static RenderedObject view(View view, RenderOptions options)
    {
        String definition = view.definition();
        String showCreate = view.showCreate();
        if (definition == null || showCreate == null) {
            throw new SchemaRenderException("MySQL does not show this user the definition of the view " + view.name()
                + ", which the view mode full dumps. Grant the user the SHOW VIEW privilege, or use the view mode signatures");
        }
        String withDefinition = withViewDefinition(showCreate, definition);
        String statement = qualify(options.definer() == DefinerMode.STRIP ? withoutDefiner(withDefinition) : withDefinition, view.name(), true);
        List<String> header = options.columnAnnotations().test(view) ? columnAnnotations(view) : List.of();
        return RenderedObject.view(view.name().schema(), view.name().name(), header, statement);
    }

    /** A view with its column annotations and a placeholder select. It needs no definition. */
    private static RenderedObject viewSignature(View view, RenderOptions options)
    {
        if (!options.columnAnnotations().test(view)) {
            throw new SchemaRenderException("The view mode signatures needs the column annotations of every MySQL view, which state its column types,"
                + " and the options leave them out above " + view.name() + ". Annotate every view, or use the view mode full or none");
        }
        if (view.columns().isEmpty()) {
            throw new SchemaRenderException("MySQL reports no columns of the view " + view.name()
                + ". The view may use a table or column that does not exist, or the user may have no SELECT privilege on it."
                + " Fix the view or grant the privilege, leave the view out with the excludes, or leave out all views with the view mode none");
        }
        String select = MySqlViewPlaceholder.select(view.columns().stream().map(column -> column.name().name()).toList());
        return RenderedObject.view(view.name().schema(), view.name().name(), columnAnnotations(view), "CREATE VIEW " + view.name().sql() + " AS " + select);
    }

    /**
     * One {@link ColumnAnnotation} line per column of the view, with MySQL's own column definition as {@code SHOW CREATE TABLE} prints it, so a reader
     * reads it with the same parser as a table's columns:
     *
     * <pre>
     * -- @column `id` bigint unsigned NOT NULL DEFAULT '0'
     * -- @column `date` datetime DEFAULT NULL
     * </pre>
     *
     * <p>A text type gets its character set where that decides its length, as {@code utf16} does.
     */
    private static List<String> columnAnnotations(View view)
    {
        return view.columns().stream().map(column -> columnAnnotation(view.name(), column)).toList();
    }

    /** @throws SchemaRenderException when the column's name or type has a line break */
    static String columnAnnotation(ObjectName view, Column column)
    {
        String type = column.type().sql();
        if (type.endsWith("text") && MySqlTextTypes.affectsLength(column.type().characterSet())) {
            type += " CHARACTER SET " + column.type().characterSet();
        }
        StringBuilder payload = new StringBuilder(column.name().sql()).append(' ').append(type);
        if (column.notNull()) {
            payload.append(" NOT NULL");
        }
        if (column.defaultValue() != null) {
            payload.append(" DEFAULT ").append(MySqlQuoting.quoteString(column.defaultValue()));
        } else if (!column.notNull()) {
            payload.append(" DEFAULT NULL");
        }
        if (column.comment() != null) {
            payload.append(" COMMENT ").append(MySqlQuoting.quoteString(column.comment()));
        }
        try {
            return ColumnAnnotation.line(payload.toString());
        } catch (IllegalArgumentException e) {
            throw new SchemaRenderException("The view " + view + " has a column whose name or type has a line break, " + payload
                + ", which a column annotation cannot hold. Exclude the view, or set the view mode none", e);
        }
    }

    /**
     * {@code CREATE TABLE `t`} and {@code VIEW `v` AS} or {@code VIEW `v` (`x`,`y`) AS} as {@code SHOW CREATE} prints them, with the schema added to the
     * name. {@code SHOW CREATE VIEW} adds it by itself to a view outside the connection's current database.
     */
    static String qualify(String statement, ObjectName name, boolean view)
    {
        String unqualified = name.quotedName();
        String qualified = name.sql();
        String prefix = view ? " VIEW " : "CREATE TABLE ";
        int at = statement.indexOf(prefix);
        int start = at + prefix.length();
        if (at >= 0 && startsWithName(statement, start, qualified, view)) {
            return statement;
        }
        if (at >= 0 && startsWithName(statement, start, unqualified, view)) {
            return statement.substring(0, start) + qualified + statement.substring(start + unqualified.length());
        }
        throw new SchemaRenderException("Not a SHOW CREATE statement of " + name + ": " + statement);
    }

    /** Whether {@code identifier} stands at {@code at}, followed by a table's elements, or by a view's select or column list. */
    private static boolean startsWithName(String statement, int at, String identifier, boolean view)
    {
        return statement.startsWith(identifier + " (", at) || (view && statement.startsWith(identifier + " AS ", at));
    }

    /** The {@code CREATE TABLE} without its {@code AUTO_INCREMENT=} option, which depends on the data. */
    static String withoutAutoIncrement(String createTable)
    {
        return MySqlTableOptions.without(createTable, option -> option.name().equals(MySqlTableOptions.AUTO_INCREMENT));
    }

    /** The {@code CREATE VIEW} without its {@code DEFINER=}, which depends on who created the view. */
    static String withoutDefiner(String createView)
    {
        return DEFINER.matcher(createView).replaceFirst("$1");
    }

    /** The {@code SHOW CREATE VIEW} statement with its select replaced by {@code definition}. */
    static String withViewDefinition(String showCreateView, String definition)
    {
        return showCreateView.substring(0, MySqlViewHead.of(showCreateView).selectStart()) + definition;
    }

    /** The {@code CREATE TABLE} without {@code ENGINE=}, {@code DEFAULT CHARSET=}, {@code COLLATE=} and {@code ROW_FORMAT=} on its closing line. */
    static String stripTableOptions(String createTable)
    {
        return MySqlTableOptions.without(createTable, option -> STRIPPED_TABLE_OPTIONS.contains(option.name())
            && !(option.name().equals("DEFAULT CHARSET") && MySqlTextTypes.affectsLength(option.value())));
    }

    /** The default collation of all the model's schemas, or null when they differ in it. */
    private static @Nullable String commonCollation(SchemaModel model)
    {
        Set<String> collations = new HashSet<>();
        for (Schema schema : model.objects(Schema.class)) {
            String collation = schema.defaultCollation();
            if (collation == null) {
                throw new SchemaRenderException("The MySQL schema " + schema.name().name() + " has no default collation in the model, which decides how the types"
                    + " of routines are written");
            }
            collations.add(collation);
        }
        return collations.size() == 1 ? collations.iterator().next() : null;
    }
}

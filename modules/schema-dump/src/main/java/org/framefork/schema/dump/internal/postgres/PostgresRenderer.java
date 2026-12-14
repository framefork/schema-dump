package org.framefork.schema.dump.internal.postgres;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.CatalogOption;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.CompositeType;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.EnumType;
import org.framefork.schema.dump.Extension;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Index;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RangeType;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException.MissingDependency;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.Trigger;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.format.Annotations;
import org.framefork.schema.dump.format.ColumnAnnotation;
import org.framefork.schema.dump.format.PostgresBodyQuote;
import org.framefork.schema.dump.format.PostgresRoutinePlaceholder;
import org.framefork.schema.dump.format.PostgresViewPlaceholder;
import org.framefork.schema.dump.internal.LoadEdges.ObjectStatement;
import org.framefork.schema.dump.internal.LoadEdges;
import org.framefork.schema.dump.internal.RenderedFile;
import org.framefork.schema.dump.internal.RenderedObject;
import org.framefork.schema.dump.internal.StatementKind;
import org.jspecify.annotations.Nullable;

/**
 * Writes a PostgreSQL {@link SchemaModel} as DDL, laid out by {@link RenderedFile}.
 *
 * <p>Names of objects and of types outside {@code pg_catalog} come with their schema. Expressions are the text PostgreSQL printed for them.
 *
 * <p>Left out: the storage parameters of tables, the comments of indexes and constraints, and the comments of extensions, which their control files set. The
 * options of views, of sequences and identity columns, of typed tables, of {@code NOT NULL} constraints, of aggregates, of foreign servers and the versions
 * of extensions are there as the {@link RenderOptions} say.
 *
 * <p>A trigger or rule is in the file when its table or view is a selected one that the file holds. Its firing state, when it is not the default, follows
 * it as an {@code ALTER TABLE}.
 *
 * <p>With the view mode {@link CodeMode#SIGNATURES}, a {@link PostgresViewPlaceholder} stands for a view's select; with {@link CodeMode#FULL}, the select is
 * the one PostgreSQL printed. With the routine mode {@link CodeMode#SIGNATURES}, a placeholder that fails when it is called stands for the body of a function
 * or procedure. An aggregate is the same in both modes. With the routine mode {@link CodeMode#NONE}, the range types are left out too.
 *
 * <p>An object that the file holds only because a rendered object needs it, along {@link DatabaseObject#dependsOn()}, gets
 * {@link Annotations#NOT_GENERATED} and only what that needs: a table, view or composite type its columns, a domain its definition without its comment.
 * These are the objects that the model marks as dependencies, and the selected views that a rendered function needs when the view mode is
 * {@link CodeMode#NONE}. A range type that only its multirange type needs gets the annotation too. {@link RenderOptions#dependencies()} decides whether the
 * file holds them. Of the sequences, the file leaves out one that a serial column of a table or view names, when the file does not hold that table or view
 * as a selected one.
 *
 * <p>Without {@link RenderOptions#annotations()}, the file holds no annotation lines but the column annotations.
 *
 * <p>Internal: {@link org.framefork.schema.dump.SchemaRenderer} is the API.
 */
public final class PostgresRenderer
{

    /** The pseudo-types that PL/pgSQL takes as parameters, besides the polymorphic ones, and the ones it only returns. */
    private static final String PLPGSQL_PARAMETER = "record";
    private static final Set<String> PLPGSQL_RESULTS = Set.of("void", "trigger", "event_trigger");

    /**
     * The edges that make the object they point to a dependency object. The other reasons only order the file: the objects they point to are in the file
     * when it holds them anyway.
     */
    private static final Set<Reference.Reason> DEPENDENCY_REASONS = EnumSet.of(Reference.Reason.ROW_TYPE, Reference.Reason.COLUMN_TYPE, Reference.Reason.BASE_TYPE);

    private PostgresRenderer()
    {
    }

    /**
     * The file's content.
     *
     * @throws SchemaRenderException when a view's column has a line break in its name or type, which a column annotation cannot hold, when the routine
     *     mode is {@link CodeMode#FULL} and the definition of a routine does not have the shape PostgreSQL prints, or when the dependency mode is
     *     {@link DependencyRenderMode#FAIL} and the rendered objects need dependency objects
     */
    public static String render(SchemaModel model, RenderOptions options)
    {
        boolean withViews = options.views() != CodeMode.NONE;
        boolean withRoutines = options.routines() != CodeMode.NONE;
        List<DatabaseObject> selected = model.objects().stream()
            .filter(object -> !object.dependency() && !(object instanceof RangeType) && (withViews || !(object instanceof View)) && (withRoutines || !(object instanceof Routine)))
            .toList();
        Dependencies dependencies = dependencies(model, selected, options.dependencies() == DependencyRenderMode.SKIP);
        List<RangeType> ranges = withRoutines ? model.objects(RangeType.class) : List.of();
        if (options.dependencies() == DependencyRenderMode.FAIL) {
            failOnDependencies(dependencies, ranges);
        }
        boolean withDependencies = options.dependencies() == DependencyRenderMode.RENDER;

        Set<ObjectName> selectedRelations = selected.stream().filter(object -> object instanceof Table || object instanceof View).map(DatabaseObject::name).collect(Collectors.toSet());
        Set<Routine> tableRoutines = tableRoutines(selected.stream().filter(Routine.class::isInstance).map(Routine.class::cast).toList());
        List<ObjectStatement> objects = new ArrayList<>();
        for (DatabaseObject object : selected) {
            switch (object) {
                case Schema schema -> objects.add(new ObjectStatement(schema, schema(schema)));
                case EnumType type -> objects.add(new ObjectStatement(type, enumType(type)));
                case CompositeType type -> objects.add(new ObjectStatement(type, compositeType(type, false)));
                case Domain domain -> objects.add(new ObjectStatement(domain, domain(domain, false)));
                case Sequence sequence -> {
                    if (selectedRelations.containsAll(sequence.serialColumnTables())) {
                        objects.add(new ObjectStatement(sequence, sequence(sequence, options)));
                    }
                }
                case Table table -> objects.add(new ObjectStatement(table, table(table, options)));
                case Routine routine -> objects.add(new ObjectStatement(routine, routine(routine, tableRoutines.contains(routine), options)));
                case View view -> objects.add(new ObjectStatement(view, view(view, false, options)));
                case RangeType range -> throw new IllegalStateException("A range type among the selected objects: " + range.name());
                case Extension extension -> objects.add(new ObjectStatement(extension, extension(extension, options)));
                case ForeignDataWrapper wrapper -> objects.add(new ObjectStatement(wrapper, wrapper(wrapper)));
                case ForeignServer server -> objects.add(new ObjectStatement(server, server(server, options)));
                case Trigger trigger -> {
                    if (selectedRelations.contains(trigger.table())) {
                        objects.add(new ObjectStatement(trigger, trigger(trigger)));
                    }
                }
                case Rule rule -> {
                    if (selectedRelations.contains(rule.table())) {
                        objects.add(new ObjectStatement(rule, rule(rule)));
                    }
                }
            }
        }
        ranges.stream().filter(range -> withDependencies || !range.dependency()).forEach(range -> objects.add(new ObjectStatement(range, rangeType(range))));
        if (withDependencies) {
            dependencies.objects().values().forEach(object -> objects.add(new ObjectStatement(object, switch (object) {
                case Table table -> rowTable(table);
                case View view -> view(view, true, options);
                case CompositeType type -> compositeType(type, true);
                case Domain domain -> domain(domain, true);
                default -> throw new SchemaRenderException("The " + kind(object) + " " + object.name() + " cannot be in the file only as a dependency");
            })));
        }
        List<RenderedObject> statements = LoadEdges.withObjectEdges(Dialect.POSTGRESQL, objects).stream()
            .map(statement -> options.annotations() ? statement : withoutAnnotations(statement))
            .toList();
        return RenderedFile.join(statements, options.order());
    }

    /** The object without the annotation lines above it, but for the column annotations. */
    private static RenderedObject withoutAnnotations(RenderedObject object)
    {
        String noColumns = Annotations.line(Annotations.NO_COLUMNS);
        List<String> headers = object.headerLines().stream().filter(line -> ColumnAnnotation.isColumnLine(line) || line.equals(noColumns)).toList();
        return object.withHeaderLines(headers);
    }

    /** @throws SchemaRenderException when there are dependency objects, naming each with the objects that need it */
    private static void failOnDependencies(Dependencies dependencies, List<RangeType> ranges)
    {
        List<String> missing = new ArrayList<>();
        dependencies.objects().forEach((key, object) -> {
            Set<String> neededBy = dependencies.neededBy().getOrDefault(key, Set.of());
            missing.add(describe(object) + ", which " + String.join(" and ", neededBy) + " " + (neededBy.size() == 1 ? "needs" : "need"));
        });
        ranges.stream().filter(RangeType::dependency)
            .forEach(range -> missing.add("the range type " + range.name() + ", which its multirange type " + range.multirange() + " needs"));
        if (!missing.isEmpty()) {
            Collections.sort(missing);
            throw new SchemaRenderException("The rendered objects need objects that the file holds only as dependencies, which the dependency mode fail refuses: "
                + String.join("; ", missing) + ". Select them with the load options, or use the dependency mode render or skip", dependencies.edges());
        }
    }

    /** The kind and name of an object in a message, with the argument types of a routine, such as {@code the function app.total(integer)}. */
    private static String describe(DatabaseObject object)
    {
        String arguments = object instanceof Routine routine ? routine.argumentTypes().stream().map(DataType::sql).collect(Collectors.joining(", ", "(", ")")) : "";
        return "the " + kind(object) + " " + object.name() + arguments;
    }

    /**
     * The dependency objects of a file.
     *
     * @param objects the objects, by their keys, in the order they were found
     * @param neededBy what needs each of them, by its key, as {@link #describe} names it, in alphabetical order
     * @param edges the edges to them, in the order they were found
     */
    private record Dependencies(Map<LoadEdges.Key, DatabaseObject> objects, Map<LoadEdges.Key, Set<String>> neededBy, List<MissingDependency> edges)
    {
    }

    /**
     * The objects that the rendered ones need, along the {@link #DEPENDENCY_REASONS} edges of {@link DatabaseObject#dependsOn()}, and that the file does
     * not hold as selected ones, by their keys.
     *
     * @param withoutMissing whether a reference to no object of the model is left out, as the file leaves out the dependencies anyway
     * @throws SchemaRenderException when a reference points to no object of the model, unless {@code withoutMissing}; it names every such reference
     */
    private static Dependencies dependencies(SchemaModel model, List<DatabaseObject> selected, boolean withoutMissing)
    {
        Map<LoadEdges.Key, DatabaseObject> byKey = new HashMap<>();
        model.objects().forEach(object -> byKey.put(LoadEdges.Key.of(Dialect.POSTGRESQL, object), object));
        Set<LoadEdges.Key> selectedKeys = selected.stream().map(object -> LoadEdges.Key.of(Dialect.POSTGRESQL, object)).collect(Collectors.toSet());
        Map<LoadEdges.Key, DatabaseObject> result = new LinkedHashMap<>();
        Map<LoadEdges.Key, Set<String>> neededBy = new HashMap<>();
        Set<MissingDependency> edges = new LinkedHashSet<>();
        Set<MissingDependency> unknown = new LinkedHashSet<>();
        Deque<DatabaseObject> found = new ArrayDeque<>(selected);
        while (!found.isEmpty()) {
            DatabaseObject object = found.remove();
            for (Reference reference : object.dependsOn()) {
                if (!DEPENDENCY_REASONS.contains(reference.reason())) {
                    continue;
                }
                LoadEdges.Key key = LoadEdges.Key.of(Dialect.POSTGRESQL, reference);
                DatabaseObject target = byKey.get(key);
                if (target == null && withoutMissing) {
                    continue;
                }
                if (target == null) {
                    unknown.add(new MissingDependency(object, reference));
                    continue;
                }
                if (selectedKeys.contains(key)) {
                    continue;
                }
                edges.add(new MissingDependency(object, reference));
                neededBy.computeIfAbsent(key, ignored -> new TreeSet<>()).add(describe(object));
                if (result.putIfAbsent(key, target) == null) {
                    found.add(target);
                }
            }
        }
        if (!unknown.isEmpty()) {
            String described = unknown.stream()
                .map(edge -> "the " + kind(edge.object()) + " " + edge.object().name() + " depends on the " + edge.reference().kind().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                    + " " + edge.reference().name())
                .collect(Collectors.joining("; "));
            throw new SchemaRenderException(Character.toUpperCase(described.charAt(0)) + described.substring(1) + ", which the model does not hold."
                + " Load the model with the dependency mode load, or render it with the dependency mode skip", List.copyOf(unknown));
        }
        return new Dependencies(result, neededBy, List.copyOf(edges));
    }

    private static String kind(DatabaseObject object)
    {
        return object.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Of several rendered functions of a schema and name that return sets, the first by the text of their arguments, which gets {@link Annotations#TABLE}. */
    private static Set<Routine> tableRoutines(List<Routine> routines)
    {
        Set<Routine> result = new HashSet<>();
        Map<ObjectName, List<Routine>> setReturning = routines.stream().filter(Routine::returnsSet).collect(Collectors.groupingBy(Routine::name));
        for (List<Routine> ofName : setReturning.values()) {
            if (ofName.size() > 1) {
                result.add(ofName.stream().min(Comparator.comparingInt(Routine::argumentOrder)).orElseThrow());
            }
        }
        return result;
    }

    private static RenderedObject schema(Schema schema)
    {
        String quoted = schema.name().quotedName();
        return RenderedObject.of(ObjectKind.SCHEMA, schema.name().schema(), schema.name().name(), "CREATE SCHEMA IF NOT EXISTS " + quoted + comment("SCHEMA", quoted, schema.comment()));
    }

    private static RenderedObject enumType(EnumType type)
    {
        String statement = "CREATE TYPE " + type.name().sql() + " AS ENUM (" + type.labels().stream().map(PostgresRenderer::literal).collect(Collectors.joining(", ")) + ")"
            + comment("TYPE", type.name().sql(), type.comment());
        return new RenderedObject(type.name().schema(), type.name().name(), ObjectKind.TYPE, List.of(), statement);
    }

    /** @param onlyColumns whether the file holds the type only for the rows a function returns */
    private static RenderedObject compositeType(CompositeType type, boolean onlyColumns)
    {
        boolean dependency = onlyColumns || type.dependency();
        StringBuilder statement = new StringBuilder("CREATE TYPE ").append(type.name().sql()).append(" AS ")
            .append(lines(type.attributes().stream().map(column -> item(column, ColumnStyle.PLAIN)).toList()))
            .append(comment("TYPE", type.name().sql(), dependency ? null : type.comment()));
        if (!dependency) {
            statement.append(columnComments(type.name().sql(), type.attributes()));
        }
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(type.attributes()));
        if (dependency) {
            headers.add(Annotations.line(Annotations.NOT_GENERATED));
        }
        return new RenderedObject(type.name().schema(), type.name().name(), ObjectKind.TYPE, headers, statement.toString());
    }

    private static RenderedObject rangeType(RangeType range)
    {
        List<String> headers = new ArrayList<>();
        for (String header : new @Nullable String[] {arrayTypeAnnotation(range.subtype()), arrayTypeAnnotation(range.name(), range.arrayType()),
            range.dependency() ? Annotations.line(Annotations.NOT_GENERATED) : null}) {
            if (header != null) {
                headers.add(header);
            }
        }
        String statement = "CREATE TYPE " + range.name().sql() + " AS RANGE (SUBTYPE = " + range.subtype().sql()
            + (range.multirangeSelected() ? ", MULTIRANGE_TYPE_NAME = " + range.multirange().sql() : "") + ")"
            + (range.dependency() ? "" : comment("TYPE", range.name().sql(), range.comment()));
        return new RenderedObject(range.name().schema(), range.name().name(), ObjectKind.TYPE, headers, statement);
    }

    /** @param dependency whether the file holds the domain only because a rendered object needs it */
    private static RenderedObject domain(Domain domain, boolean dependency)
    {
        List<String> headers = new ArrayList<>();
        String arrayType = arrayTypeAnnotation(domain.baseType());
        if (arrayType != null) {
            headers.add(arrayType);
        }
        if (dependency) {
            headers.add(Annotations.line(Annotations.NOT_GENERATED));
        }
        StringBuilder statement = new StringBuilder("CREATE DOMAIN ").append(domain.name().sql()).append(" AS ").append(domain.baseType().sql());
        if (domain.collation() != null) {
            statement.append(" COLLATE ").append(domain.collation());
        }
        if (domain.notNull()) {
            statement.append(" NOT NULL");
        }
        for (Domain.Check check : domain.checks()) {
            statement.append("\n  CONSTRAINT ").append(check.name().sql()).append(' ').append(check.definition());
        }
        if (domain.defaultValue() != null) {
            // Last, so a reader does not have to parse the expression to find its end.
            statement.append("\n  DEFAULT ").append(domain.defaultValue());
        }
        if (!dependency) {
            statement.append(comment("DOMAIN", domain.name().sql(), domain.comment()));
        }
        return new RenderedObject(domain.name().schema(), domain.name().name(), ObjectKind.DOMAIN, headers, statement.toString());
    }

    private static RenderedObject sequence(Sequence sequence, RenderOptions options)
    {
        String quoted = sequence.name().sql();
        String statement = "CREATE SEQUENCE " + quoted + " AS " + sequence.dataType().sql()
            + " START " + sequence.start() + " INCREMENT " + sequence.increment()
            + " MINVALUE " + sequence.minValue() + " MAXVALUE " + sequence.maxValue() + (options.sequenceOptions() && sequence.cache() != 1 ? " CACHE " + sequence.cache() : "")
            + (sequence.cycle() ? " CYCLE" : "")
            + comment("SEQUENCE", quoted, sequence.comment());
        return RenderedObject.of(ObjectKind.SEQUENCE, sequence.name().schema(), sequence.name().name(), statement);
    }

    private static RenderedObject table(Table table, RenderOptions options)
    {
        if (table.dependency()) {
            return rowTable(table);
        }
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(table.columns()));
        List<String> items = new ArrayList<>();
        ColumnStyle style = new ColumnStyle(table.name().name(), options.sequenceOptions(), options.notNullConstraints());
        ObjectName ofType = options.typedTables() ? table.ofType() : null;
        for (Column column : table.columns()) {
            if (ofType == null) {
                items.add(item(column, style));
            } else {
                String constraints = columnConstraints(column, style);
                if (!constraints.isEmpty()) {
                    items.add(column.name().sql() + " WITH OPTIONS" + constraints);
                }
            }
        }
        for (Table.Constraint constraint : table.constraints()) {
            String definition = constraint.definition();
            if (constraint.type() == Table.ConstraintType.FOREIGN_KEY) {
                definition = qualifyReferencedTable(definition, Objects.requireNonNull(constraint.referencedTableInDefinition(), "the referenced table of a foreign key"),
                    Objects.requireNonNull(constraint.referencedTable(), "the referenced table of a foreign key").sql());
                if (constraint.matchingUniqueIndexes() > 1) {
                    headers.add(Annotations.line(Annotations.REFERENCES, constraint.name().sql() + " " + Objects.requireNonNull(constraint.index(), "the index of a foreign key").sql()));
                }
                if (constraint.implicit()) {
                    headers.add(Annotations.line(Annotations.CONSTRAINT, constraint.name().sql() + " " + definition));
                    continue;
                }
            }
            items.add("CONSTRAINT " + constraint.name().sql() + " " + definition);
        }
        String quoted = table.name().sql();
        boolean foreign = table.type() == Table.Type.FOREIGN;
        StringBuilder statement = new StringBuilder(foreign ? "CREATE FOREIGN TABLE " : table.unlogged() ? "CREATE UNLOGGED TABLE " : "CREATE TABLE ").append(quoted).append(' ');
        if (ofType == null) {
            statement.append(lines(items));
        } else {
            statement.append("OF ").append(ofType.sql()).append(items.isEmpty() ? "" : " " + lines(items));
        }
        if (table.partitionKey() != null) {
            statement.append(" PARTITION BY ").append(table.partitionKey());
        }
        if (!table.parents().isEmpty() && !table.partition()) {
            statement.append(" INHERITS (").append(table.parents().stream().map(ObjectName::sql).collect(Collectors.joining(", "))).append(')');
        }
        if (table.server() != null) {
            statement.append(" SERVER ").append(table.server().sql());
        }
        for (Index index : table.indexes()) {
            statement.append(";\n").append(index.definition());
        }
        if (table.partition()) {
            statement.append(";\nALTER TABLE ONLY ").append(table.parents().getFirst().sql()).append(" ATTACH PARTITION ").append(quoted).append(' ').append(table.partitionBound());
        }
        statement.append(comment(foreign ? "FOREIGN TABLE" : "TABLE", quoted, table.comment()));
        statement.append(columnComments(quoted, table.columns()));
        return new RenderedObject(table.name().schema(), table.name().name(), ObjectKind.TABLE, headers, statement.toString());
    }

    /** A table that the file holds only for the rows a function returns: an ordinary table with the columns. */
    private static RenderedObject rowTable(Table table)
    {
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(table.columns()));
        headers.add(Annotations.line(Annotations.NOT_GENERATED));
        String statement = "CREATE TABLE " + table.name().sql() + " " + lines(table.columns().stream().map(column -> item(column, ColumnStyle.PLAIN)).toList());
        return new RenderedObject(table.name().schema(), table.name().name(), ObjectKind.TABLE, headers, statement);
    }

    /** @param onlyColumns whether the file holds the view only for the rows a function returns */
    private static RenderedObject view(View view, boolean onlyColumns, RenderOptions options)
    {
        boolean dependency = onlyColumns || view.dependency();
        String quoted = view.name().sql();
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(view.columns()));
        if (options.columnAnnotations().test(view)) {
            for (Column column : view.columns()) {
                headers.add(columnAnnotation(quoted, column.name().sql(), column.type().sql()));
            }
            if (view.columns().isEmpty()) {
                headers.add(Annotations.line(Annotations.NO_COLUMNS));
            }
        }
        if (dependency) {
            headers.add(Annotations.line(Annotations.NOT_GENERATED));
        }
        String select = options.views() == CodeMode.FULL && !dependency
            ? Objects.requireNonNull(view.definition(), () -> "the select of the view " + view.name())
            : PostgresViewPlaceholder.select(view.columns().stream().map(column -> new PostgresViewPlaceholder.Column(column.name().sql(), column.type().sql())).toList());
        String kind = view.materialized() ? "MATERIALIZED VIEW" : "VIEW";
        boolean withOptions = options.viewOptions() && !dependency;
        StringBuilder statement = new StringBuilder("CREATE ").append(kind).append(' ').append(quoted)
            .append(withOptions && !view.options().isEmpty() ? " WITH (" + view.options().stream().map(option -> option.name() + "=" + literal(option.value()))
                .collect(Collectors.joining(", ")) + ")" : "")
            .append(" AS\n").append(select.endsWith(";") ? select.substring(0, select.length() - 1) : select);
        if (withOptions && options.views() == CodeMode.FULL && view.checkOption() != null) {
            statement.append("\n  WITH ").append(view.checkOption().name()).append(" CHECK OPTION");
        }
        for (Column column : view.columns()) {
            if (column.defaultValue() != null) {
                statement.append(";\nALTER VIEW ").append(quoted).append(" ALTER COLUMN ").append(column.name().sql()).append(" SET DEFAULT ").append(column.defaultValue());
            }
        }
        if (!dependency) {
            for (Index index : view.indexes()) {
                statement.append(";\n").append(index.definition());
            }
            statement.append(comment(kind, quoted, view.comment()));
            statement.append(columnComments(quoted, view.columns()));
        }
        return new RenderedObject(view.name().schema(), view.name().name(), view.materialized() ? ObjectKind.MATERIALIZED_VIEW : ObjectKind.VIEW, headers,
            statement.toString());
    }

    /** @throws SchemaRenderException when the name or the type has a line break */
    static String columnAnnotation(String view, String column, String type)
    {
        try {
            return ColumnAnnotation.line(column + " " + type);
        } catch (IllegalArgumentException e) {
            throw new SchemaRenderException("The view " + view + " has a column whose name or type has a line break, " + column + " " + type
                + ", which a column annotation cannot hold. Exclude the view, or set the view mode none", e);
        }
    }

    /** @param table whether the routine gets {@link Annotations#TABLE} */
    private static RenderedObject routine(Routine routine, boolean table, RenderOptions options)
    {
        CodeMode mode = options.routines();
        Routine.Aggregate aggregate = routine.aggregate();
        List<String> inputTypes = routine.argumentTypes().stream().map(DataType::sql).toList();
        String signature = aggregate != null && inputTypes.isEmpty() ? "(*)" : "(" + String.join(", ", inputTypes) + ")";
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(routine));
        if (routine.overload() != null) {
            headers.add(Annotations.line(Annotations.OVERLOAD, String.valueOf(routine.overload())));
        }
        if (table) {
            headers.add(Annotations.line(Annotations.TABLE));
        }
        String statement;
        if (aggregate != null) {
            headers.add(Annotations.line(Annotations.RETURNS, returnType(routine).sql()));
            statement = options.fullAggregates() ? fullAggregateStatement(routine, aggregate) : aggregateStatement(routine, aggregate);
        } else if (mode == CodeMode.FULL) {
            statement = declaration(routine) + "\n" + code(Objects.requireNonNull(routine.definition(), () -> "the definition of " + routine.name()),
                Objects.requireNonNull(routine.definitionArguments(), "the arguments of a definition"), routine.definitionResult(), routine.sqlBody());
        } else {
            statement = declaration(routine) + placeholder(routine);
        }
        String type = switch (routine.type()) {
            case AGGREGATE -> "AGGREGATE";
            case PROCEDURE -> "PROCEDURE";
            case FUNCTION -> "FUNCTION";
        };
        return new RenderedObject(routine.name().schema(), routine.name().name() + signature, routine.type() == Routine.Type.PROCEDURE ? ObjectKind.PROCEDURE : ObjectKind.FUNCTION,
            headers, statement + comment(type, routine.name().sql() + signature, routine.comment()));
    }

    private static Set<String> arrayTypeAnnotations(Routine routine)
    {
        Set<String> headers = new LinkedHashSet<>();
        List<DataType> types = new ArrayList<>(routine.parameters().stream().map(Routine.Parameter::type).toList());
        types.add(returnType(routine));
        for (DataType type : types) {
            String header = arrayTypeAnnotation(type);
            if (header != null) {
                headers.add(header);
            }
        }
        return headers;
    }

    /** A function or procedure up to what it returns. */
    private static String declaration(Routine routine)
    {
        StringBuilder result = new StringBuilder("CREATE ").append(routine.type() == Routine.Type.PROCEDURE ? "PROCEDURE" : "FUNCTION").append(' ').append(routine.name().sql())
            .append(routine.parameters().stream().filter(parameter -> parameter.mode() != Routine.Mode.TABLE).map(PostgresRenderer::item).collect(Collectors.joining(", ", "(", ")")));
        if (routine.type() != Routine.Type.PROCEDURE) {
            List<String> columns = routine.parameters().stream().filter(parameter -> parameter.mode() == Routine.Mode.TABLE).map(PostgresRenderer::item).toList();
            result.append(" RETURNS ").append(!columns.isEmpty() ? "TABLE(" + String.join(", ", columns) + ")" : (routine.returnsSet() ? "SETOF " : "") + returnType(routine).sql());
        }
        return result.toString();
    }

    private static String item(Routine.Parameter parameter)
    {
        String mode = switch (parameter.mode()) {
            case OUT -> "OUT ";
            case INOUT -> "INOUT ";
            case VARIADIC -> "VARIADIC ";
            case IN, TABLE -> "";
        };
        return mode + (parameter.name() == null ? "" : parameter.name().sql() + " ") + parameter.type().sql()
            + (parameter.defaultValue() == null ? "" : " DEFAULT " + parameter.defaultValue());
    }

    /** An aggregate with what it takes to create one. Its other options are left out, the ORDER BY of an ordered-set aggregate among them. */
    private static String aggregateStatement(Routine routine, Routine.Aggregate aggregate)
    {
        return "CREATE AGGREGATE " + routine.name().sql()
            + (routine.parameters().isEmpty() ? "(*)" : routine.parameters().stream().map(PostgresRenderer::item).collect(Collectors.joining(", ", "(", ")")))
            + " (SFUNC = " + aggregate.stateFunction().sql() + ", STYPE = " + aggregate.stateType().sql()
            + (aggregate.finalFunction() == null ? "" : ", FINALFUNC = " + aggregate.finalFunction().sql())
            + (aggregate.initialValue() == null ? "" : ", INITCOND = " + literal(aggregate.initialValue())) + ")";
    }

    /** An aggregate with every option that it has, as {@code CREATE AGGREGATE} states it. */
    private static String fullAggregateStatement(Routine routine, Routine.Aggregate aggregate)
    {
        List<String> parameters = routine.parameters().stream().map(PostgresRenderer::item).toList();
        String signature;
        if (aggregate.kind() == Routine.Aggregate.Kind.NORMAL) {
            signature = parameters.isEmpty() ? "(*)" : "(" + String.join(", ", parameters) + ")";
        } else if (!parameters.isEmpty() && aggregate.directArguments() == parameters.size() && routine.parameters().getLast().mode() == Routine.Mode.VARIADIC) {
            // A variadic direct argument stands for the aggregated ones too, as PostgreSQL prints it.
            signature = "(" + String.join(", ", parameters) + " ORDER BY " + parameters.getLast() + ")";
        } else {
            List<String> direct = parameters.subList(0, aggregate.directArguments());
            signature = "(" + (direct.isEmpty() ? "" : String.join(", ", direct) + " ") + "ORDER BY "
                + String.join(", ", parameters.subList(aggregate.directArguments(), parameters.size())) + ")";
        }
        Routine.Aggregate.Modify defaultModify = aggregate.kind() == Routine.Aggregate.Kind.NORMAL ? Routine.Aggregate.Modify.READ_ONLY : Routine.Aggregate.Modify.READ_WRITE;
        List<String> items = new ArrayList<>();
        items.add("SFUNC = " + aggregate.stateFunction().sql());
        items.add("STYPE = " + aggregate.stateType().sql());
        if (aggregate.stateSpace() != 0) {
            items.add("SSPACE = " + aggregate.stateSpace());
        }
        if (aggregate.finalFunction() != null) {
            items.add("FINALFUNC = " + aggregate.finalFunction().sql());
        }
        if (aggregate.finalExtra()) {
            items.add("FINALFUNC_EXTRA");
        }
        if (aggregate.finalModify() != defaultModify) {
            items.add("FINALFUNC_MODIFY = " + aggregate.finalModify().name());
        }
        if (aggregate.combineFunction() != null) {
            items.add("COMBINEFUNC = " + aggregate.combineFunction().sql());
        }
        if (aggregate.serialFunction() != null) {
            items.add("SERIALFUNC = " + aggregate.serialFunction().sql());
        }
        if (aggregate.deserialFunction() != null) {
            items.add("DESERIALFUNC = " + aggregate.deserialFunction().sql());
        }
        if (aggregate.initialValue() != null) {
            items.add("INITCOND = " + literal(aggregate.initialValue()));
        }
        Routine.Aggregate.Moving moving = aggregate.moving();
        if (moving != null) {
            items.add("MSFUNC = " + moving.stateFunction().sql());
            items.add("MINVFUNC = " + moving.inverseFunction().sql());
            items.add("MSTYPE = " + moving.stateType().sql());
            if (moving.stateSpace() != 0) {
                items.add("MSSPACE = " + moving.stateSpace());
            }
            if (moving.finalFunction() != null) {
                items.add("MFINALFUNC = " + moving.finalFunction().sql());
            }
            if (moving.finalExtra()) {
                items.add("MFINALFUNC_EXTRA");
            }
            if (moving.finalModify() != defaultModify) {
                items.add("MFINALFUNC_MODIFY = " + moving.finalModify().name());
            }
            if (moving.initialValue() != null) {
                items.add("MINITCOND = " + literal(moving.initialValue()));
            }
        }
        if (aggregate.sortOperator() != null) {
            items.add("SORTOP = OPERATOR(" + aggregate.sortOperator().sql() + ")");
        }
        if (aggregate.parallel() != Routine.Aggregate.Parallel.UNSAFE) {
            items.add("PARALLEL = " + aggregate.parallel().name());
        }
        if (aggregate.kind() == Routine.Aggregate.Kind.HYPOTHETICAL) {
            items.add("HYPOTHETICAL");
        }
        return "CREATE AGGREGATE " + routine.name().sql() + signature + " (" + String.join(", ", items) + ")";
    }

    private static RenderedObject extension(Extension extension, RenderOptions options)
    {
        return RenderedObject.of(ObjectKind.EXTENSION, extension.name().schema(), extension.name().name(), "CREATE EXTENSION IF NOT EXISTS " + extension.name().quotedName()
            + " WITH SCHEMA " + extension.name().quotedSchema() + (options.extensionVersions() ? " VERSION " + literal(extension.version()) : ""));
    }

    private static RenderedObject wrapper(ForeignDataWrapper wrapper)
    {
        String quoted = wrapper.name().sql();
        String statement = "CREATE FOREIGN DATA WRAPPER " + quoted + (wrapper.handler() == null ? "" : " HANDLER " + wrapper.handler().sql())
            + (wrapper.validator() == null ? "" : " VALIDATOR " + wrapper.validator().sql()) + options(wrapper.options())
            + comment("FOREIGN DATA WRAPPER", quoted, wrapper.comment());
        return RenderedObject.of(ObjectKind.FOREIGN_DATA_WRAPPER, wrapper.name().schema(), wrapper.name().name(), statement);
    }

    private static RenderedObject server(ForeignServer server, RenderOptions options)
    {
        String quoted = server.name().sql();
        String statement = "CREATE SERVER " + quoted + (server.type() == null ? "" : " TYPE " + literal(server.type()))
            + (server.version() == null ? "" : " VERSION " + literal(server.version())) + " FOREIGN DATA WRAPPER " + server.wrapper().sql()
            + (options.foreignServerOptions() ? options(server.options()) : "") + comment("SERVER", quoted, server.comment());
        return RenderedObject.of(ObjectKind.FOREIGN_SERVER, server.name().schema(), server.name().name(), statement);
    }

    /** {@code OPTIONS (…)} after another clause, or the empty string without options. */
    private static String options(List<CatalogOption> options)
    {
        return options.isEmpty() ? "" : options.stream().map(option -> identifier(option.name()) + " " + literal(option.value())).collect(Collectors.joining(", ", " OPTIONS (", ")"));
    }

    /** A name as an SQL identifier, in double quotes unless it is a plain lower-case one. */
    private static String identifier(String name)
    {
        return name.matches("[a-z_][a-z0-9_]*") ? name : "\"" + name.replace("\"", "\"\"") + "\"";
    }

    private static RenderedObject trigger(Trigger trigger)
    {
        String on = trigger.name().quotedName() + " ON " + trigger.table().sql();
        String statement = trigger.definition() + firingState(trigger.table(), "TRIGGER", trigger.name(), trigger.state()) + comment("TRIGGER", on, trigger.comment());
        return new RenderedObject(StatementKind.TRIGGER, trigger.table().schema(), trigger.table().name(), trigger.name().name(), List.of(), statement, List.of());
    }

    private static RenderedObject rule(Rule rule)
    {
        String on = rule.name().quotedName() + " ON " + rule.table().sql();
        String statement = rule.definition() + firingState(rule.table(), "RULE", rule.name(), rule.state()) + comment("RULE", on, rule.comment());
        return new RenderedObject(StatementKind.RULE, rule.table().schema(), rule.table().name(), rule.name().name(), List.of(), statement, List.of());
    }

    /** The statement that sets when a trigger or rule fires, after another one, or the empty string for the default. */
    private static String firingState(ObjectName table, String kind, ObjectName name, Trigger.FiringState state)
    {
        String change = switch (state) {
            case ENABLED -> null;
            case DISABLED -> "DISABLE";
            case REPLICA -> "ENABLE REPLICA";
            case ALWAYS -> "ENABLE ALWAYS";
        };
        return change == null ? "" : ";\nALTER TABLE " + table.sql() + " " + change + " " + kind + " " + name.quotedName();
    }

    private static String placeholder(Routine routine)
    {
        // A function in SQL can have a parameter and a result column of one name, one in PL/pgSQL cannot.
        Set<String> names = new HashSet<>();
        boolean refused = routine.parameters().stream().map(Routine.Parameter::name).anyMatch(name -> name != null && !names.add(name.sql()))
            || routine.parameters().stream().anyMatch(parameter -> !isPlpgsqlParameter(parameter.type()))
            || !(isPlpgsqlParameter(returnType(routine)) || PLPGSQL_RESULTS.contains(returnType(routine).name().name()));
        return refused ? PostgresRoutinePlaceholder.INTERNAL : PostgresRoutinePlaceholder.PLPGSQL;
    }

    /** What a routine returns, which PostgreSQL states for every one, {@code void} for a procedure. */
    private static DataType returnType(Routine routine)
    {
        return Objects.requireNonNull(routine.returnType(), () -> "the result of " + routine.name());
    }

    private static boolean isPlpgsqlParameter(DataType type)
    {
        String name = type.name().name();
        return !type.pseudo() || name.equals(PLPGSQL_PARAMETER) || (name.startsWith("any") && !name.equals("any"));
    }

    /**
     * What follows the signature in the definition that PostgreSQL prints. It ends with the body, which a reader must not read: it is in dollar quotes, with a
     * tag that PostgreSQL picked because the body does not have it. A body that PostgreSQL prints without quotes, because it keeps it parsed, gets comments
     * around it that do the same, which a reader looks for at the end of the body.
     *
     * @param arguments the parameters as the definition has them
     * @param result what the function returns, or null for a procedure
     * @param sqlBody the body that PostgreSQL keeps parsed, or null
     * @throws SchemaRenderException when the definition does not have the shape PostgreSQL prints
     */
    static String code(String definition, String arguments, @Nullable String result, @Nullable String sqlBody)
    {
        // The arguments hold defaults, so the definition's own text does not say where they end.
        String signatureEnd = "(" + arguments + ")\n" + (result == null ? "" : " RETURNS " + result + "\n");
        int start = definition.indexOf(signatureEnd);
        String end = (sqlBody == null ? "" : sqlBody) + "\n";
        if (start < 0 || !definition.endsWith(end)) {
            throw new SchemaRenderException("Not a definition of a routine with the arguments " + arguments + ": " + definition);
        }
        String code = definition.substring(start + signatureEnd.length(), definition.length() - 1);
        if (sqlBody == null) {
            return code;
        }
        return code.substring(0, code.length() - sqlBody.length()) + PostgresBodyQuote.quote(sqlBody);
    }

    /**
     * What a column of a table states beyond its name and type.
     *
     * @param table the table's name, which the name the database chooses for a {@code NOT NULL} constraint starts with, or null for no table
     * @param sequenceOptions whether an identity column states its sequence, see {@link RenderOptions#sequenceOptions()}
     * @param notNullConstraints whether a {@code NOT NULL} constraint states its name, see {@link RenderOptions#notNullConstraints()}
     */
    private record ColumnStyle(@Nullable String table, boolean sequenceOptions, boolean notNullConstraints)
    {

        /** As a composite type's attribute, or as a column of a table that the file holds only for its rows. */
        static final ColumnStyle PLAIN = new ColumnStyle(null, false, false);
    }

    /** A column of a table or an attribute of a composite type, as a line of its statement. */
    private static String item(Column column, ColumnStyle style)
    {
        StringBuilder item = new StringBuilder(column.name().sql()).append(' ').append(column.type().sql());
        if (column.collation() != null) {
            item.append(" COLLATE ").append(column.collation());
        }
        return item.append(columnConstraints(column, style)).toString();
    }

    /** What follows a column's name, type and collation: its identity, generation, {@code NOT NULL} and default. */
    private static String columnConstraints(Column column, ColumnStyle style)
    {
        StringBuilder item = new StringBuilder();
        switch (column.identity()) {
            case ALWAYS -> item.append(" GENERATED ALWAYS AS IDENTITY");
            case BY_DEFAULT -> item.append(" GENERATED BY DEFAULT AS IDENTITY");
            case NONE -> {
            }
        }
        Column.IdentitySequence sequence = column.identitySequence();
        if (column.identity() != Column.Identity.NONE && style.sequenceOptions() && sequence != null) {
            item.append(" (SEQUENCE NAME ").append(sequence.name().sql()).append(" START WITH ").append(sequence.start()).append(" INCREMENT BY ").append(sequence.increment())
                .append(" MINVALUE ").append(sequence.minValue()).append(" MAXVALUE ").append(sequence.maxValue()).append(" CACHE ").append(sequence.cache())
                .append(sequence.cycle() ? " CYCLE)" : " NO CYCLE)");
        }
        if (column.generation() != Column.Generation.NONE) {
            item.append(" GENERATED ALWAYS AS (").append(column.generationExpression()).append(") ").append(column.generation() == Column.Generation.VIRTUAL ? "VIRTUAL" : "STORED");
        }
        if (column.notNull()) {
            Column.NotNullConstraint constraint = column.notNullConstraint();
            if (style.notNullConstraints() && constraint != null
                && (constraint.noInherit() || !constraint.name().name().equals(style.table() + "_" + column.name().name() + "_not_null"))) {
                item.append(" CONSTRAINT ").append(constraint.name().sql()).append(" NOT NULL").append(constraint.noInherit() ? " NO INHERIT" : "");
            } else {
                item.append(" NOT NULL");
            }
        }
        if (column.defaultValue() != null) {
            // Last, so a reader does not have to parse the expression to find its end.
            item.append(" DEFAULT ").append(column.defaultValue());
        }
        return item.toString();
    }

    /** A foreign key's definition with the schema of the table it references, which PostgreSQL leaves out when it is on the {@code search_path}. */
    static String qualifyReferencedTable(String definition, String referenced, String qualified)
    {
        String references = " REFERENCES " + referenced + "(";
        int at = definition.indexOf(references);
        if (at < 0) {
            throw new SchemaRenderException("Not a foreign key that references " + referenced + ": " + definition);
        }
        return definition.substring(0, at) + " REFERENCES " + qualified + "(" + definition.substring(at + references.length());
    }

    /** The {@link Annotations#ARRAY_TYPE} lines for the types of the columns. */
    private static List<String> arrayTypeAnnotations(List<Column> columns)
    {
        return columns.stream().flatMap(column -> Stream.ofNullable(arrayTypeAnnotation(column.type()))).distinct().toList();
    }

    /** The {@link Annotations#ARRAY_TYPE} line of an array of a type outside {@code pg_catalog} whose array type is not named {@code _<type>}, or null. */
    static @Nullable String arrayTypeAnnotation(DataType type)
    {
        ObjectName element = type.element();
        return element == null || element.schema().equals("pg_catalog") ? null : arrayTypeAnnotation(element, type.name());
    }

    private static @Nullable String arrayTypeAnnotation(ObjectName element, ObjectName arrayType)
    {
        return arrayType.name().equals("_" + element.name()) ? null : Annotations.line(Annotations.ARRAY_TYPE, element.sql() + " " + arrayType.quotedName());
    }

    /** The items in parentheses, one per line. */
    private static String lines(List<String> items)
    {
        return items.isEmpty() ? "()" : "(\n  " + String.join(",\n  ", items) + "\n)";
    }

    /** The comments of the columns of a table, or of the attributes of a composite type. */
    private static String columnComments(String quoted, List<Column> columns)
    {
        StringBuilder comments = new StringBuilder();
        for (Column column : columns) {
            comments.append(comment("COLUMN", quoted + "." + column.name().sql(), column.comment()));
        }
        return comments.toString();
    }

    /** A {@code COMMENT ON} after another statement, or the empty string when there is no comment. */
    private static String comment(String kind, String quoted, @Nullable String comment)
    {
        return comment == null ? "" : ";\nCOMMENT ON " + kind + " " + quoted + " IS " + literal(comment);
    }

    /**
     * A string literal. One with a carriage return is escaped: a reader takes a carriage return and a line feed for the line end that a checkout made of a
     * line feed.
     */
    static String literal(String value)
    {
        String quoted = value.replace("'", "''");
        return value.indexOf('\r') < 0 ? "'" + quoted + "'" : "E'" + quoted.replace("\\", "\\\\").replace("\r", "\\r") + "'";
    }
}

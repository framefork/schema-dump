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
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.Access;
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
import org.framefork.schema.dump.Event;
import org.framefork.schema.dump.Extension;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Identifier;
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
 * as a selected one and no other object of the file needs the sequence, other than as its owner.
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

    /** The schemas of what every database has, which the file needs not create. */
    private static final Set<String> SYSTEM_SCHEMAS = Set.of("pg_catalog", "information_schema");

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
        Set<ObjectName> extensions = selected.stream().filter(Extension.class::isInstance).map(DatabaseObject::name).collect(Collectors.toSet());
        Dependencies dependencies = dependencies(model, selected, options.dependencies() == DependencyRenderMode.SKIP, options.systemObjects(), extensions);
        List<RangeType> ranges = withRoutines ? model.objects(RangeType.class) : List.of();
        List<Extension> dependencyExtensions = model.objects(Extension.class).stream().filter(Extension::dependency).toList();
        if (options.dependencies() == DependencyRenderMode.FAIL) {
            failOnDependencies(dependencies, ranges, dependencyExtensions);
        }
        boolean withDependencies = options.dependencies() == DependencyRenderMode.RENDER;

        Set<ObjectName> selectedRelations = selected.stream().filter(object -> object instanceof Table || object instanceof View).map(DatabaseObject::name).collect(Collectors.toSet());
        Set<ObjectName> views = model.objects(View.class).stream().map(View::name).collect(Collectors.toSet());
        // A trigger or rule goes with its table, unless the table is not in the model at all, such as in a file of only the triggers and rules, which loads
        // after a file of the tables. The options leave out the ones of a table that the model holds and the file does not, such as of a view of the mode none.
        Set<ObjectName> relations = model.objects().stream().filter(object -> object instanceof Table || object instanceof View).map(DatabaseObject::name)
            .collect(Collectors.toSet());
        Predicate<ObjectName> withItsTriggers = table -> selectedRelations.contains(table) || !relations.contains(table);
        // A serial sequence goes with its tables, unless another object of the file takes values from it, such as a table whose default borrows it.
        Set<ObjectName> usedSequences = selected.stream()
            .filter(object -> !(object instanceof Trigger trigger) || withItsTriggers.test(trigger.table()))
            .filter(object -> !(object instanceof Rule rule) || withItsTriggers.test(rule.table()))
            .flatMap(object -> object.dependsOn().stream())
            .filter(reference -> reference.kind() == ObjectKind.SEQUENCE && reference.reason() != Reference.Reason.OWNED_BY)
            .map(Reference::name)
            .collect(Collectors.toSet());
        Set<Routine> tableRoutines = tableRoutines(selected.stream().filter(Routine.class::isInstance).map(Routine.class::cast).toList());
        List<ObjectStatement> objects = new ArrayList<>();
        List<Later> later = new ArrayList<>();
        Map<ObjectName, Table> tables = model.objects(Table.class).stream().collect(Collectors.toMap(Table::name, table -> table, (first, second) -> first));
        Cycles cycles = new Cycles(model);
        for (DatabaseObject object : selected) {
            switch (object) {
                case Schema schema -> objects.add(new ObjectStatement(schema, schema(schema)));
                case EnumType type -> objects.add(new ObjectStatement(type, enumType(type)));
                case CompositeType type -> objects.add(new ObjectStatement(type, compositeType(type, false)));
                case Domain domain -> objects.add(new ObjectStatement(domain, domain(domain, false, options, later)));
                case Sequence sequence -> {
                    if (selectedRelations.containsAll(sequence.serialColumnTables()) || usedSequences.contains(sequence.name())) {
                        RenderedObject statement = sequence(sequence, options);
                        objects.add(new ObjectStatement(sequence, statement));
                        Sequence.OwnedBy owner = sequence.ownedBy();
                        if (options.sequenceOptions() && owner != null && selectedRelations.contains(owner.table())) {
                            later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.SEQUENCE_OWNER, "OWNED BY", "ALTER SEQUENCE " + sequence.name().sql()
                                + " OWNED BY " + owner.table().sql() + "." + owner.column().sql(), Reference.Reason.OWNED_BY,
                                List.of(new RenderedObject.Id(ObjectKind.TABLE, owner.table().schema(), owner.table().name())))));
                        }
                    }
                }
                case Table table -> {
                    RelationStatement statement = table(table, options, later, tables, cycles);
                    objects.add(new ObjectStatement(statement.without(table), statement.statement()));
                }
                case Routine routine -> objects.add(new ObjectStatement(routine, routine(routine, tableRoutines.contains(routine), options)));
                case View view -> {
                    RelationStatement statement = view(view, false, options, later, cycles);
                    objects.add(new ObjectStatement(statement.without(view), statement.statement()));
                }
                case RangeType range -> throw new IllegalStateException("A range type among the selected objects: " + range.name());
                case Extension extension -> objects.add(new ObjectStatement(extension, extension(extension, options, null)));
                case ForeignDataWrapper wrapper -> objects.add(new ObjectStatement(wrapper, wrapper(wrapper)));
                case ForeignServer server -> objects.add(new ObjectStatement(server, server(server, options)));
                case Trigger trigger -> {
                    ObjectName root = trigger.clonedFrom();
                    if (root != null) {
                        if (withItsTriggers.test(trigger.table()) && withItsTriggers.test(root)) {
                            later.add(new Later(clonedTriggerState(trigger, root)));
                        }
                    } else if (withItsTriggers.test(trigger.table())) {
                        objects.add(new ObjectStatement(trigger, trigger(trigger, views.contains(trigger.table()))));
                    }
                }
                case Rule rule -> {
                    if (withItsTriggers.test(rule.table())) {
                        objects.add(new ObjectStatement(rule, rule(rule, views.contains(rule.table()))));
                    }
                }
                case Event event -> throw new SchemaRenderException("PostgreSQL has no events, so a PostgreSQL model cannot hold " + event.name());
            }
        }
        ranges.stream().filter(range -> withDependencies || !range.dependency()).forEach(range -> objects.add(new ObjectStatement(range, rangeType(range))));
        if (withDependencies) {
            dependencies.objects().values().forEach(object -> objects.add(new ObjectStatement(object, switch (object) {
                case Table table -> rowTable(table);
                case View view -> view(view, true, options, later, cycles).statement();
                case CompositeType type -> compositeType(type, true);
                case Domain domain -> domain(domain, true, options, later);
                default -> throw new SchemaRenderException("The " + kind(object) + " " + object.name() + " cannot be in the file only as a dependency");
            })));
            dependencyExtensions.forEach(extension -> objects.add(new ObjectStatement(extension, extension(extension, options, model.schemas()))));
        }
        Map<String, Access> schemaAccess = new HashMap<>();
        for (ObjectStatement each : objects) {
            if (each.object() instanceof Schema schema && schema.access() != null) {
                schemaAccess.put(schema.name().name(), schema.access());
            }
        }
        objects.replaceAll(each -> withAccessAndState(each, options, later, schemaAccess));
        LoadEdges edges = new LoadEdges(Dialect.POSTGRESQL);
        objects.forEach(each -> edges.add(each.object(), each.statement()));
        List<RenderedObject> statements = Stream.concat(objects.stream().map(each -> each.statement().withDependsOn(edges.objectEdges(each.object()))),
                later.stream().map(each -> each.statement().withDependsOn(Stream.concat(each.statement().dependsOn().stream(), each.references().stream()
                    .flatMap(reference -> Stream.ofNullable(edges.resolve(reference)).map(id -> new RenderedObject.Edge(id, reference.reason())))).distinct().toList())))
            .map(statement -> options.annotations() ? statement : withoutAnnotations(statement))
            .toList();
        return RenderedFile.join(statements, options.order(), preamble(model, options));
    }

    /**
     * The object's statement with its owner and its row-level security as the options ask for them; and in {@code later} the statements of its privileges,
     * its policies and its sequence values.
     */
    private static ObjectStatement withAccessAndState(ObjectStatement each, RenderOptions options, List<Later> later, Map<String, Access> schemaAccess)
    {
        DatabaseObject object = each.object();
        RenderedObject statement = each.statement();
        if (object.dependency()) {
            return each;
        }
        StringBuilder text = new StringBuilder(statement.statement());
        Access access = object.access();
        String target = grantTarget(object);
        if (access != null && target != null) {
            if (options.owners()) {
                text.append(";\nALTER ").append(object instanceof ForeignServer ? "SERVER " + object.name().quotedName() : target).append(" OWNER TO ").append(identifier(access.owner()));
            }
            String grants = grants(target, access, object instanceof Schema ? null : schemaAccess.get(object.name().schema()), object.name().quotedSchema());
            if (options.grants() && !grants.isEmpty()) {
                later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.GRANT, target, grants, Reference.Reason.RELATION_USAGE, schemaGrant(object, statement))));
            }
        }
        if (object instanceof Table table) {
            if (options.rowLevelSecurity()) {
                if (table.rowSecurity()) {
                    text.append(";\nALTER TABLE ").append(table.name().sql()).append(" ENABLE ROW LEVEL SECURITY");
                }
                if (table.forceRowSecurity()) {
                    text.append(";\nALTER TABLE ").append(table.name().sql()).append(" FORCE ROW LEVEL SECURITY");
                }
                for (Table.Policy policy : table.policies()) {
                    later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.POLICY, policy.name().name(), policy(table, policy), Reference.Reason.RELATION_USAGE,
                        List.of()), policy.dependsOn()));
                }
            }
            if (options.grants()) {
                // An identity column's sequence is no object of the model, and the table creates it.
                for (Column column : table.columns()) {
                    Column.IdentitySequence identity = column.identitySequence();
                    Access sequenceAccess = identity == null ? null : identity.access();
                    if (identity != null && sequenceAccess != null && column.identity() != Column.Identity.NONE && column.local()) {
                        String sequenceTarget = "SEQUENCE " + identity.name().sql();
                        String grants = grants(sequenceTarget, sequenceAccess, schemaAccess.get(table.name().schema()), table.name().quotedSchema());
                        if (!grants.isEmpty()) {
                            later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.GRANT, sequenceTarget, grants, Reference.Reason.RELATION_USAGE,
                                schemaGrant(object, statement))));
                        }
                    }
                }
            }
            if (options.sequenceValues()) {
                for (Column column : table.columns()) {
                    Column.IdentitySequence identity = column.identitySequence();
                    if (identity != null && column.identity() != Column.Identity.NONE && column.local()) {
                        String value = setval(identity.name(), identity.lastValue(), identity.called(), identity.start());
                        if (value != null) {
                            later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.SEQUENCE_VALUE, column.name().name(), value, Reference.Reason.RELATION_USAGE,
                                List.of())));
                        }
                    }
                }
            }
        }
        if (object instanceof Sequence sequence && options.sequenceValues()) {
            String value = setval(sequence.name(), sequence.lastValue(), sequence.called(), sequence.start());
            if (value != null) {
                later.add(new Later(RenderedObject.ownedBy(statement, StatementKind.SEQUENCE_VALUE, "VALUE", value, Reference.Reason.RELATION_USAGE, List.of())));
            }
        }
        return text.length() == statement.statement().length() ? each : new ObjectStatement(object, statement.withStatement(text.toString()));
    }

    /**
     * The object as {@code ALTER} names it, such as {@code TABLE app.t} or {@code ROUTINE app.f(integer)}, or null for one that has no owner; a foreign server
     * is {@code FOREIGN SERVER}, as {@code GRANT} names it.
     */
    private static @Nullable String grantTarget(DatabaseObject object)
    {
        return switch (object) {
            case Schema schema -> "SCHEMA " + schema.name().quotedName();
            case EnumType type -> "TYPE " + type.name().sql();
            case CompositeType type -> "TYPE " + type.name().sql();
            case RangeType range -> "TYPE " + range.name().sql();
            case Domain domain -> "DOMAIN " + domain.name().sql();
            case Sequence sequence -> "SEQUENCE " + sequence.name().sql();
            case Table table -> (table.type() == Table.Type.FOREIGN ? "FOREIGN TABLE " : "TABLE ") + table.name().sql();
            case View view -> (view.materialized() ? "MATERIALIZED VIEW " : "VIEW ") + view.name().sql();
            case Routine routine -> "ROUTINE " + routine.name().sql() + routine.argumentTypes().stream().map(DataType::sql).collect(Collectors.joining(", ", "(", ")"));
            case ForeignDataWrapper wrapper -> "FOREIGN DATA WRAPPER " + wrapper.name().quotedName();
            case ForeignServer server -> "FOREIGN SERVER " + server.name().quotedName();
            default -> null;
        };
    }

    /**
     * The {@code REVOKE} and {@code GRANT} statements that turn the privileges the object has without any into its own, joined, or the empty string when they
     * are the same. {@code GRANT} names every relation a table, which it is to it. A privilege that a role other than the owner granted, through a grant
     * option, is granted as that role, with {@code SET ROLE}, after the grant that gave the role the option. When the schema's privileges {@code schema}
     * show that the role has no {@code USAGE} on the schema, which it needs for the grant, the role gets it for the grant only.
     */
    private static String grants(String target, Access access, @Nullable Access schema, String quotedSchema)
    {
        String on = target;
        for (String relation : List.of("FOREIGN TABLE ", "MATERIALIZED VIEW ", "VIEW ")) {
            if (target.startsWith(relation)) {
                on = "TABLE " + target.substring(relation.length());
            }
        }
        List<String> statements = new ArrayList<>();
        Map<String, Set<String>> revoked = new LinkedHashMap<>();
        access.defaultPrivileges().stream().filter(privilege -> !access.privileges().contains(privilege))
            .forEach(privilege -> revoked.computeIfAbsent(privilege.grantee(), ignored -> new LinkedHashSet<>()).add(privilege(privilege)));
        for (Map.Entry<String, Set<String>> each : revoked.entrySet()) {
            statements.add("REVOKE " + String.join(", ", each.getValue()) + " ON " + on + " FROM " + grantee(each.getKey()));
        }

        List<Access.Privilege> remaining = new ArrayList<>(access.privileges().stream().filter(privilege -> !access.defaultPrivileges().contains(privilege)).toList());
        // The grant options that the roles hold, as role, privilege and column; the owner holds every one.
        Set<List<String>> options = new HashSet<>();
        access.privileges().stream().filter(privilege -> privilege.grantable() && access.defaultPrivileges().contains(privilege))
            .forEach(privilege -> options.add(option(privilege.grantee(), privilege)));
        while (!remaining.isEmpty()) {
            List<Access.Privilege> ready = remaining.stream().filter(privilege -> privilege.grantor().equals(access.owner())
                || options.contains(option(privilege.grantor(), privilege)) || options.contains(List.of(privilege.grantor(), privilege.privilege(), ""))).toList();
            // A chain whose start the catalog does not show still loads, in the catalog's order.
            List<Access.Privilege> round = ready.isEmpty() ? List.copyOf(remaining) : ready;
            remaining.removeAll(round);
            Map<List<Object>, Set<String>> granted = new LinkedHashMap<>();
            for (Access.Privilege privilege : round) {
                granted.computeIfAbsent(List.of(privilege.grantor(), privilege.grantee(), privilege.grantable()), ignored -> new LinkedHashSet<>()).add(privilege(privilege));
                if (privilege.grantable()) {
                    options.add(option(privilege.grantee(), privilege));
                }
            }
            for (Map.Entry<List<Object>, Set<String>> each : granted.entrySet()) {
                String grantor = (String) each.getKey().get(0);
                String grant = "GRANT " + String.join(", ", each.getValue()) + " ON " + on + " TO " + grantee((String) each.getKey().get(1))
                    + (Boolean.TRUE.equals(each.getKey().get(2)) ? " WITH GRANT OPTION" : "");
                if (grantor.equals(access.owner())) {
                    statements.add(grant);
                } else if (schema == null || hasUsage(schema, grantor)) {
                    statements.add("SET ROLE " + identifier(grantor) + ";\n" + grant + ";\nRESET ROLE");
                } else {
                    // The role lost USAGE on the schema after it granted the privilege, which PostgreSQL keeps.
                    statements.add("GRANT USAGE ON SCHEMA " + quotedSchema + " TO " + identifier(grantor) + ";\nSET ROLE " + identifier(grantor) + ";\n" + grant
                        + ";\nRESET ROLE;\nREVOKE USAGE ON SCHEMA " + quotedSchema + " FROM " + identifier(grantor));
                }
            }
        }
        return String.join(";\n", statements);
    }

    /**
     * The privileges on the object's schema, when the file states any, which come before the privileges on the object: a role that grants a privilege on it
     * through a grant option needs {@code USAGE} on the schema.
     */
    private static List<RenderedObject.Id> schemaGrant(DatabaseObject object, RenderedObject statement)
    {
        if (object instanceof Schema || statement.schema().isEmpty()) {
            return List.of();
        }
        return List.of(new RenderedObject.Id(StatementKind.GRANT, statement.schema(), statement.schema(), "SCHEMA " + object.name().quotedSchema()));
    }

    /** Whether the schema's privileges give the role {@code USAGE}, itself or through {@code PUBLIC}, or it owns the schema. */
    private static boolean hasUsage(Access schema, String role)
    {
        return schema.owner().equals(role) || schema.privileges().stream()
            .anyMatch(privilege -> privilege.privilege().equals("USAGE") && (privilege.grantee().equals(role) || privilege.grantee().isEmpty()));
    }

    private static String privilege(Access.Privilege privilege)
    {
        Identifier column = privilege.column();
        return privilege.privilege() + (column == null ? "" : " (" + column.sql() + ")");
    }

    private static List<String> option(String role, Access.Privilege privilege)
    {
        Identifier column = privilege.column();
        return List.of(role, privilege.privilege(), column == null ? "" : column.name());
    }

    private static String grantee(String role)
    {
        return role.isEmpty() ? "PUBLIC" : identifier(role);
    }

    private static String policy(Table table, Table.Policy policy)
    {
        return "CREATE POLICY " + policy.name().sql() + " ON " + table.name().sql() + " AS " + (policy.permissive() ? "PERMISSIVE" : "RESTRICTIVE") + " FOR " + policy.command()
            + " TO " + String.join(", ", policy.roles()) + (policy.using() == null ? "" : " USING (" + policy.using() + ")")
            + (policy.withCheck() == null ? "" : " WITH CHECK (" + policy.withCheck() + ")");
    }

    /** The {@code setval} of a sequence that was used, or null for one in its initial state or whose value the loader could not read. */
    private static @Nullable String setval(ObjectName sequence, @Nullable Long lastValue, boolean called, long start)
    {
        if (lastValue == null || (!called && lastValue == start)) {
            return null;
        }
        return "SELECT pg_catalog.setval(" + literal(sequence.sql()) + ", " + lastValue + ", " + called + ")";
    }

    /** The session settings that the file starts with, see {@link RenderOptions#sessionPreamble()}. */
    private static List<String> preamble(SchemaModel model, RenderOptions options)
    {
        if (!options.sessionPreamble()) {
            return List.of();
        }
        List<String> result = new ArrayList<>(List.of("SET check_function_bodies = off", "SET client_min_messages = warning"));
        String searchPath = model.searchPath();
        if (searchPath != null) {
            result.add("SET search_path = " + searchPath(searchPath));
        }
        return result;
    }

    /**
     * The {@code search_path} as {@code SET} takes it: each name as {@code quote_ident} writes it, and an empty one, which PostgreSQL prints as {@code ""}
     * after {@code SET search_path = ''}, as the empty string {@code ''}, which psql takes. A value that a session got other than through {@code SET}, such as
     * through {@code set_config} or a connection parameter, may hold a name that the file could not state bare, such as {@code my-app} or one with a
     * {@code ;}; it is quoted too. A value that {@code SET} wrote, such as {@code "$user", public}, stays as it is.
     *
     * @throws SchemaRenderException when the value is not a list of names, which PostgreSQL would not have taken
     */
    static String searchPath(String searchPath)
    {
        List<String> names = PostgresIdentifiers.split(searchPath);
        if (names == null) {
            throw new SchemaRenderException("The search_path of the model is not a list of names: " + searchPath);
        }
        return names.isEmpty() ? "''" : names.stream().map(name -> name.isEmpty() ? "''" : PostgresIdentifiers.quote(name)).collect(Collectors.joining(", "));
    }

    /** The object without the annotation lines above it, but for the column annotations. */
    private static RenderedObject withoutAnnotations(RenderedObject object)
    {
        String noColumns = Annotations.line(Annotations.NO_COLUMNS);
        List<String> headers = object.headerLines().stream().filter(line -> ColumnAnnotation.isColumnLine(line) || line.equals(noColumns)).toList();
        return object.withHeaderLines(headers);
    }

    /** @throws SchemaRenderException when there are dependency objects, naming each with the objects that need it */
    private static void failOnDependencies(Dependencies dependencies, List<RangeType> ranges, List<Extension> extensions)
    {
        List<String> missing = new ArrayList<>();
        dependencies.objects().forEach((key, object) -> {
            Set<String> neededBy = dependencies.neededBy().getOrDefault(key, Set.of());
            missing.add(describe(object) + ", which " + String.join(" and ", neededBy) + " " + (neededBy.size() == 1 ? "needs" : "need"));
        });
        ranges.stream().filter(RangeType::dependency)
            .forEach(range -> missing.add("the range type " + range.name() + ", which its multirange type " + range.multirange() + " needs"));
        extensions.forEach(extension -> missing.add("the extension " + extension.name().name() + " in the schema " + extension.name().schema()
            + ", which objects of the loaded schemas use"));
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
     * @param systemObjects whether the objects of {@code pg_catalog} and {@code information_schema} are dependencies too, see
     *     {@link RenderOptions#systemObjects()}
     * @param extensions the extensions that the file holds as selected objects; an object that one of them owns is no dependency, the extension creates it
     * @throws SchemaRenderException when a reference points to no object of the model, unless {@code withoutMissing}; it names every such reference
     */
    private static Dependencies dependencies(SchemaModel model, List<DatabaseObject> selected, boolean withoutMissing, boolean systemObjects, Set<ObjectName> extensions)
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
                if (!DEPENDENCY_REASONS.contains(reference.reason()) || (!systemObjects && SYSTEM_SCHEMAS.contains(reference.name().schema()))) {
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
                if (selectedKeys.contains(key) || ownedByOneOf(target, extensions)) {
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

    /** Whether one of the extensions owns the object, along its {@link Reference.Reason#EXTENSION_OBJECT} edge. */
    private static boolean ownedByOneOf(DatabaseObject object, Set<ObjectName> extensions)
    {
        return !extensions.isEmpty() && object.dependsOn().stream()
            .anyMatch(reference -> reference.reason() == Reference.Reason.EXTENSION_OBJECT && extensions.contains(reference.name()));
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

    /**
     * @param dependency whether the file holds the domain only because a rendered object needs it
     * @param later where a check added {@code NOT VALID} goes, as a statement after the tables, with {@link RenderOptions#separateConstraints()}
     */
    private static RenderedObject domain(Domain domain, boolean dependency, RenderOptions options, List<Later> later)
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
        List<Domain.Check> invalid = new ArrayList<>();
        for (Domain.Check check : domain.checks()) {
            if (options.separateConstraints() && !check.validated()) {
                invalid.add(check);
            } else {
                statement.append("\n  CONSTRAINT ").append(check.name().sql()).append(' ').append(check.definition());
            }
        }
        if (domain.defaultValue() != null) {
            // Last, so a reader does not have to parse the expression to find its end.
            statement.append("\n  DEFAULT ").append(domain.defaultValue());
        }
        if (!dependency) {
            statement.append(comment("DOMAIN", domain.name().sql(), domain.comment()));
        }
        RenderedObject result = new RenderedObject(domain.name().schema(), domain.name().name(), ObjectKind.DOMAIN, headers, statement.toString());
        for (Domain.Check check : invalid) {
            later.add(new Later(RenderedObject.ownedBy(result, StatementKind.CONSTRAINT, check.name().name(), "ALTER DOMAIN " + domain.name().sql() + " ADD CONSTRAINT "
                + check.name().sql() + " " + check.definition(), Reference.Reason.TYPE_USAGE, List.of())));
        }
        return result;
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

    /**
     * A statement after the tables, with the edges of the model that it needs besides its owner, which resolve once every statement of the file is known.
     *
     * @param statement the statement
     * @param references what it needs
     */
    private record Later(RenderedObject statement, List<Reference> references)
    {

        Later(RenderedObject statement)
        {
            this(statement, List.of());
        }
    }

    /**
     * A table's or view's statement, and the edges of its indexes and constraints that it does not need, as they stand in statements of their own.
     *
     * @param statement the statement
     * @param removed the edges that the statement does not need
     */
    private record RelationStatement(RenderedObject statement, Set<Reference> removed)
    {

        /** The object, without the edges that its statement does not need. */
        DatabaseObject without(DatabaseObject object)
        {
            return removed.isEmpty() ? object
                : PostgresDependencyLoader.withDependsOn(object, object.dependsOn().stream().filter(reference -> !removed.contains(reference)).toList());
        }
    }

    /**
     * Which edges of an index or constraint lead back to its own table or view, such as a function that takes the table's rows: such a part cannot stand in
     * its table's statement, which the function waits for.
     */
    private static final class Cycles
    {

        private final Map<LoadEdges.Key, DatabaseObject> byKey = new HashMap<>();

        Cycles(SchemaModel model)
        {
            model.objects().forEach(object -> byKey.putIfAbsent(LoadEdges.Key.of(Dialect.POSTGRESQL, object), object));
        }

        /** The references that lead back to the object, along the edges that order the file. */
        Set<Reference> back(List<Reference> references, DatabaseObject object)
        {
            LoadEdges.Key target = LoadEdges.Key.of(Dialect.POSTGRESQL, object);
            Set<Reference> result = new LinkedHashSet<>();
            for (Reference reference : references) {
                if (LoadEdges.ordersObject(reference.reason()) && reaches(LoadEdges.Key.of(Dialect.POSTGRESQL, reference), target)) {
                    result.add(reference);
                }
            }
            return result;
        }

        private boolean reaches(LoadEdges.Key from, LoadEdges.Key target)
        {
            Set<LoadEdges.Key> seen = new HashSet<>();
            Deque<LoadEdges.Key> found = new ArrayDeque<>(List.of(from));
            while (!found.isEmpty()) {
                LoadEdges.Key key = found.remove();
                if (key.equals(target)) {
                    return true;
                }
                DatabaseObject object = byKey.get(key);
                if (object == null || !seen.add(key)) {
                    continue;
                }
                object.dependsOn().stream().filter(reference -> LoadEdges.ordersObject(reference.reason()))
                    .forEach(reference -> found.add(LoadEdges.Key.of(Dialect.POSTGRESQL, reference)));
            }
            return false;
        }
    }

    /**
     * A table's statement. With {@link RenderOptions#separateConstraints()}, the constraints that go after the tables are added to {@code later}, each as a
     * statement that needs the table, and so is an index or a check that calls a function, which may take the table's rows.
     *
     * @param tables the tables of the model by their names, of which an inheritance child takes the columns that it inherits
     */
    private static RelationStatement table(Table table, RenderOptions options, List<Later> later, Map<ObjectName, Table> tables, Cycles cycles)
    {
        if (table.dependency()) {
            return new RelationStatement(rowTable(table), Set.of());
        }
        String quoted = table.name().sql();
        RenderedObject owner = RenderedObject.table(table.name().schema(), table.name().name(), "CREATE TABLE " + quoted);
        boolean separate = options.separateConstraints();
        Set<Reference> removed = new LinkedHashSet<>();
        Table parent = table.partition() ? tables.get(table.parents().getFirst()) : null;
        // An inheritance child gets from INHERITS what it does not define itself. A partition states everything, as ATTACH PARTITION checks it.
        boolean inheritance = !table.parents().isEmpty() && !table.partition();
        boolean onlyLocal = !options.inheritedColumns() && inheritance;
        List<String> headers = new ArrayList<>(arrayTypeAnnotations(table.columns()));
        List<String> items = new ArrayList<>();
        // A partition gets the identity of its partitioned table's column by ATTACH PARTITION, which refuses a partition with one of its own.
        ColumnStyle style = new ColumnStyle(table.name().name(), options.sequenceOptions(), options.notNullConstraints(), separate,
            options.inheritedColumns() || !table.partition());
        ObjectName ofType = options.typedTables() ? table.ofType() : null;
        List<String> inheritedChanges = new ArrayList<>();
        for (Column column : table.columns()) {
            Column stated = column;
            if (onlyLocal) {
                inheritedChanges.addAll(inheritedColumnChanges(table, column, tables));
                if (!column.local()) {
                    continue;
                }
                if (inheritedNotNull(column)) {
                    // Its NOT NULL comes from a parent, which INHERITS merges; stated here, it would be the child's own.
                    stated = new Column(column.name(), column.type(), column.collation(), column.identity(), column.generation(), false, column.defaultValue(),
                        column.generationExpression(), column.comment(), column.identitySequence(), column.local(), null, column.invisible(),
                        column.autoIncrement(), column.onUpdate(), column.defaultExpression());
                }
            }
            if (ofType == null) {
                items.add(item(stated, style));
            } else {
                String constraints = columnConstraints(column, style);
                if (!constraints.isEmpty()) {
                    items.add(column.name().sql() + " WITH OPTIONS" + constraints);
                }
            }
            Column.NotNullConstraint notNull = column.notNullConstraint();
            if (style.separateInvalid() && notNull != null && !notNull.validated()) {
                later.add(new Later(RenderedObject.ownedBy(owner, StatementKind.CONSTRAINT, notNull.name().name(), "ALTER TABLE " + quoted + " ADD CONSTRAINT "
                    + notNull.name().sql() + " NOT NULL " + column.name().sql() + (notNull.noInherit() ? " NO INHERIT" : "") + " NOT VALID", Reference.Reason.RELATION_USAGE,
                    List.of())));
            }
        }
        Set<String> keys = new HashSet<>();
        for (Table.Constraint constraint : table.constraints()) {
            if (onlyLocal && !constraint.local()) {
                continue;
            }
            // A partition's constraint that its partitioned table adds after the tables comes with it, as that statement recurses to the partitions.
            if (separate && parent != null && !constraint.local() && constraintAfterTables(parent, constraint.name(), tables, cycles)) {
                continue;
            }
            String definition = constraint.definition();
            boolean foreignKey = constraint.type() == Table.ConstraintType.FOREIGN_KEY;
            if (foreignKey) {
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
            String key = uniqueKey(constraint);
            boolean duplicate = key != null && !keys.add(key);
            String alter = "ALTER TABLE " + quoted + " ADD CONSTRAINT " + constraint.name().sql() + " " + definition;
            if (separate && foreignKey) {
                if (!(table.partition() && constraint.fromParentTable())) {
                    ObjectName referenced = Objects.requireNonNull(constraint.referencedTable(), "the referenced table of a foreign key");
                    later.add(new Later(RenderedObject.ownedBy(owner, StatementKind.FOREIGN_KEY, constraint.name().name(), alter, Reference.Reason.FOREIGN_KEY,
                        List.of(new RenderedObject.Id(ObjectKind.TABLE, referenced.schema(), referenced.name()))), constraint.dependsOn()));
                }
            } else if (separate && (!constraint.validated() || duplicate || !cycles.back(constraint.dependsOn(), table).isEmpty())) {
                removed.addAll(cycles.back(constraint.dependsOn(), table));
                later.add(new Later(RenderedObject.ownedBy(owner, StatementKind.CONSTRAINT, constraint.name().name(), alter, Reference.Reason.RELATION_USAGE, List.of()),
                    constraint.dependsOn()));
            } else {
                items.add("CONSTRAINT " + constraint.name().sql() + " " + definition);
            }
        }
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
        if (inheritance) {
            statement.append(" INHERITS (").append(table.parents().stream().map(ObjectName::sql).collect(Collectors.joining(", "))).append(')');
        }
        if (table.server() != null) {
            statement.append(" SERVER ").append(table.server().sql());
            if (options.foreignTableOptions()) {
                statement.append(options(table.foreignOptions()));
            }
        }
        inheritedChanges.forEach(change -> statement.append(";\nALTER TABLE ONLY ").append(quoted).append(" ALTER COLUMN ").append(change));
        for (Index index : table.indexes()) {
            Set<Reference> back = separate ? cycles.back(index.dependsOn(), table) : Set.of();
            if (separate && indexWithItsParent(table, index, tables, cycles)) {
                continue;
            }
            if (!back.isEmpty()) {
                removed.addAll(back);
                // After the partitions are attached, an index of a partitioned table has to create and attach theirs, which ON ONLY leaves out.
                String definition = table.type() == Table.Type.PARTITIONED ? index.definition().replaceFirst(" ON ONLY ", " ON ") : index.definition();
                later.add(new Later(RenderedObject.ownedBy(owner, StatementKind.INDEX, index.name().name(), definition, Reference.Reason.RELATION_USAGE, List.of()),
                    index.dependsOn()));
            } else {
                statement.append(";\n").append(index.definition());
            }
        }
        if (table.partition()) {
            statement.append(";\nALTER TABLE ONLY ").append(table.parents().getFirst().sql()).append(" ATTACH PARTITION ").append(quoted).append(' ').append(table.partitionBound());
        }
        statement.append(comment(foreign ? "FOREIGN TABLE" : "TABLE", quoted, table.comment()));
        statement.append(columnComments(quoted, table.columns()));
        return new RelationStatement(new RenderedObject(table.name().schema(), table.name().name(), ObjectKind.TABLE, headers, statement.toString()), removed);
    }

    /**
     * Whether a table's constraint of the name stands after the tables, with {@link RenderOptions#separateConstraints()}: a foreign key, a constraint added
     * {@code NOT VALID}, one whose edges lead back to its table, or one that a partition gets from such a constraint of its partitioned table.
     */
    private static boolean constraintAfterTables(Table table, Identifier name, Map<ObjectName, Table> tables, Cycles cycles)
    {
        Table.Constraint constraint = table.constraints().stream().filter(each -> each.name().equals(name)).findFirst().orElse(null);
        if (constraint == null) {
            return false;
        }
        if (constraint.type() == Table.ConstraintType.FOREIGN_KEY || !constraint.validated() || !cycles.back(constraint.dependsOn(), table).isEmpty()) {
            return true;
        }
        Table parent = table.partition() ? tables.get(table.parents().getFirst()) : null;
        return parent != null && !constraint.local() && constraintAfterTables(parent, name, tables, cycles);
    }

    /**
     * Whether a partition's index comes with the index of its partitioned table that it is attached to, as that one stands after the tables and creates
     * the indexes of the partitions, with the names PostgreSQL chooses.
     */
    private static boolean indexWithItsParent(Table table, Index index, Map<ObjectName, Table> tables, Cycles cycles)
    {
        Identifier parentIndex = index.parent();
        Table parent = table.partition() ? tables.get(table.parents().getFirst()) : null;
        if (parentIndex == null || parent == null) {
            return false;
        }
        Index attachedTo = parent.indexes().stream().filter(each -> each.name().equals(parentIndex)).findFirst().orElse(null);
        return attachedTo != null && (!cycles.back(attachedTo.dependsOn(), parent).isEmpty() || indexWithItsParent(parent, attachedTo, tables, cycles));
    }

    /** Whether a PostgreSQL 18 column's {@code NOT NULL} constraint is one that the table only inherits. */
    private static boolean inheritedNotNull(Column column)
    {
        Column.NotNullConstraint constraint = column.notNullConstraint();
        return column.notNull() && constraint != null && !constraint.local();
    }

    /**
     * What an inheritance child sets on a column that it inherits, unlike its parents, as {@code ALTER COLUMN} clauses: a {@code NOT NULL} that no parent has,
     * and a default other than the parents' one, or none where a parent has one. A column of a parent that the model does not hold is compared with nothing:
     * its {@code NOT NULL} and default are set.
     */
    private static List<String> inheritedColumnChanges(Table table, Column column, Map<ObjectName, Table> tables)
    {
        if (column.generation() != Column.Generation.NONE || column.identity() != Column.Identity.NONE) {
            return List.of();
        }
        List<Column> inherited = new ArrayList<>();
        boolean allParents = true;
        for (ObjectName parent : table.parents()) {
            Table parentTable = tables.get(parent);
            if (parentTable == null) {
                allParents = false;
                continue;
            }
            parentTable.columns().stream().filter(other -> other.name().equals(column.name())).forEach(inherited::add);
        }
        if (inherited.isEmpty() && (allParents || column.local())) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        String name = column.name().sql();
        if (column.notNull() && inherited.stream().noneMatch(Column::notNull) && !column.local() && !inheritedNotNull(column)) {
            result.add(name + " SET NOT NULL");
        }
        String inheritedDefault = inherited.stream().map(Column::defaultValue).filter(Objects::nonNull).findFirst().orElse(null);
        if (column.local()) {
            if (column.defaultValue() == null && inheritedDefault != null) {
                result.add(name + " DROP DEFAULT");
            }
        } else if (column.defaultValue() == null ? inheritedDefault != null : !column.defaultValue().equals(inheritedDefault)) {
            result.add(column.defaultValue() == null ? name + " DROP DEFAULT" : name + " SET DEFAULT " + column.defaultValue());
        }
        return result;
    }

    /**
     * What a primary key or unique constraint covers, the text after {@code PRIMARY KEY} or {@code UNIQUE}, which is the same for a unique constraint that
     * duplicates another one; null for any other constraint.
     */
    private static @Nullable String uniqueKey(Table.Constraint constraint)
    {
        String definition = constraint.definition();
        return switch (constraint.type()) {
            case PRIMARY_KEY -> definition.startsWith("PRIMARY KEY ") ? definition.substring("PRIMARY KEY ".length()) : null;
            case UNIQUE -> definition.startsWith("UNIQUE ") ? definition.substring("UNIQUE ".length()) : null;
            case EXCLUSION, FOREIGN_KEY, CHECK -> null;
        };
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
    private static RelationStatement view(View view, boolean onlyColumns, RenderOptions options, List<Later> later, Cycles cycles)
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
        Set<Reference> removed = new LinkedHashSet<>();
        List<Index> separated = new ArrayList<>();
        if (!dependency) {
            for (Index index : view.indexes()) {
                Set<Reference> back = options.separateConstraints() ? cycles.back(index.dependsOn(), view) : Set.of();
                if (back.isEmpty()) {
                    statement.append(";\n").append(index.definition());
                } else {
                    removed.addAll(back);
                    separated.add(index);
                }
            }
            statement.append(comment(kind, quoted, view.comment()));
            statement.append(columnComments(quoted, view.columns()));
        }
        RenderedObject result = new RenderedObject(view.name().schema(), view.name().name(), view.materialized() ? ObjectKind.MATERIALIZED_VIEW : ObjectKind.VIEW, headers,
            statement.toString());
        for (Index index : separated) {
            later.add(new Later(RenderedObject.ownedBy(result, StatementKind.INDEX, index.name().name(), index.definition(), Reference.Reason.RELATION_USAGE, List.of()),
                index.dependsOn()));
        }
        return new RelationStatement(result, removed);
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

    /**
     * @param loadedSchemas for an extension that the file holds only because objects need it, the schemas of the model; its own schema is created before it
     *     when it is not one of them. Null for a selected extension.
     */
    private static RenderedObject extension(Extension extension, RenderOptions options, @Nullable List<String> loadedSchemas)
    {
        String schema = loadedSchemas == null || loadedSchemas.contains(extension.name().schema()) ? "" : "CREATE SCHEMA IF NOT EXISTS " + extension.name().quotedSchema() + ";\n";
        return new RenderedObject(extension.name().schema(), extension.name().name(), ObjectKind.EXTENSION,
            loadedSchemas == null ? List.of() : List.of(Annotations.line(Annotations.NOT_GENERATED)), schema + "CREATE EXTENSION IF NOT EXISTS "
            + extension.name().quotedName() + " WITH SCHEMA " + extension.name().quotedSchema() + (options.extensionVersions() ? " VERSION " + literal(extension.version()) : ""));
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

    /** @param onView whether the trigger is on a view, whose triggers fire as PostgreSQL decides: it refuses to change their state */
    private static RenderedObject trigger(Trigger trigger, boolean onView)
    {
        String on = trigger.name().quotedName() + " ON " + trigger.table().sql();
        String statement = trigger.definition() + (onView ? "" : firingState(trigger.table(), "TRIGGER", trigger.name(), trigger.state()))
            + comment("TRIGGER", on, trigger.comment());
        return new RenderedObject(StatementKind.TRIGGER, trigger.table().schema(), trigger.table().name(), trigger.name().name(), List.of(), statement, List.of());
    }

    /** @param onView whether the rule is on a view, whose rules PostgreSQL refuses to disable */
    private static RenderedObject rule(Rule rule, boolean onView)
    {
        String on = rule.name().quotedName() + " ON " + rule.table().sql();
        String statement = rule.definition() + (onView ? "" : firingState(rule.table(), "RULE", rule.name(), rule.state())) + comment("RULE", on, rule.comment());
        return new RenderedObject(StatementKind.RULE, rule.table().schema(), rule.table().name(), rule.name().name(), List.of(), statement, List.of());
    }

    /**
     * The state of a trigger that a partition got from the trigger of its partitioned table at the top, {@code root}, which the file creates, and whose
     * state goes to every partition; this one's only, after it.
     */
    private static RenderedObject clonedTriggerState(Trigger trigger, ObjectName root)
    {
        String change = switch (trigger.state()) {
            case ENABLED -> "ENABLE";
            case DISABLED -> "DISABLE";
            case REPLICA -> "ENABLE REPLICA";
            case ALWAYS -> "ENABLE ALWAYS";
        };
        return new RenderedObject(StatementKind.TRIGGER, trigger.table().schema(), trigger.table().name(), trigger.name().name(), List.of(),
            "ALTER TABLE ONLY " + trigger.table().sql() + " " + change + " TRIGGER " + trigger.name().quotedName(),
            List.of(new RenderedObject.Edge(new RenderedObject.Id(StatementKind.TRIGGER, root.schema(), root.name(), trigger.name().name()), Reference.Reason.RELATION_USAGE),
                new RenderedObject.Edge(new RenderedObject.Id(ObjectKind.TABLE, trigger.table().schema(), trigger.table().name()), Reference.Reason.RELATION_USAGE)));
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
     * @param separateInvalid whether a {@code NOT NULL} constraint added {@code NOT VALID} is left out, as a statement after the tables adds it, see
     *     {@link RenderOptions#separateConstraints()}
     * @param identity whether an identity column states its identity; a partition gets it from its partitioned table
     */
    private record ColumnStyle(@Nullable String table, boolean sequenceOptions, boolean notNullConstraints, boolean separateInvalid, boolean identity)
    {

        /** As a composite type's attribute, or as a column of a table that the file holds only for its rows. */
        static final ColumnStyle PLAIN = new ColumnStyle(null, false, false, false, true);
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
        Column.Identity identity = style.identity() ? column.identity() : Column.Identity.NONE;
        switch (identity) {
            case ALWAYS -> item.append(" GENERATED ALWAYS AS IDENTITY");
            case BY_DEFAULT -> item.append(" GENERATED BY DEFAULT AS IDENTITY");
            case NONE -> {
            }
        }
        Column.IdentitySequence sequence = column.identitySequence();
        if (identity != Column.Identity.NONE && style.sequenceOptions() && sequence != null) {
            item.append(" (SEQUENCE NAME ").append(sequence.name().sql())
                .append(sequence.dataType().sql().equals(column.type().sql()) ? "" : " AS " + sequence.dataType().sql())
                .append(" START WITH ").append(sequence.start()).append(" INCREMENT BY ").append(sequence.increment())
                .append(" MINVALUE ").append(sequence.minValue()).append(" MAXVALUE ").append(sequence.maxValue()).append(" CACHE ").append(sequence.cache())
                .append(sequence.cycle() ? " CYCLE)" : " NO CYCLE)");
        }
        if (column.generation() != Column.Generation.NONE) {
            item.append(" GENERATED ALWAYS AS (").append(column.generationExpression()).append(") ").append(column.generation() == Column.Generation.VIRTUAL ? "VIRTUAL" : "STORED");
        }
        Column.NotNullConstraint invalid = column.notNullConstraint();
        if (column.notNull() && !(style.separateInvalid() && invalid != null && !invalid.validated())) {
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

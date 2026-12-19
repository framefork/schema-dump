package org.framefork.schema.dump.mysql.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DefinerMode;
import org.framefork.schema.dump.DependencyLoadMode;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.Event;
import org.framefork.schema.dump.GeneratedInvisiblePrimaryKeyMode;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.Index;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.LoadWarning;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaLoader;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.SchemaRenderer;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.Trigger;
import org.framefork.schema.dump.UnreadableDefinitionMode;
import org.framefork.schema.dump.UnreadableDefinitionsException;
import org.framefork.schema.dump.View;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Dumps the fixtures of one MySQL image with every combination of options and compares each dump with its golden file, see {@link GoldenFiles}. A
 * subclass per image runs it. A dump is a load and a render.
 *
 * <p>All fixtures load into one container, in a fixed order, as root, before the first dump. The dumps run as root, but for the case of a user who may
 * not see the bodies of routines.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class MySqlGoldenSuite
{

    private static final List<String> SCHEMAS = List.of("app", "app_reporting");

    /** The views that a reader cannot type without a header. */
    private static final List<String> COMPUTED_VIEWS = List.of("app\\.(big_orders|counts|first_ids|measures|numbers|order_totals|order_labels|site_extremes|value_rows)",
        "app_reporting\\.(labelled_days|monthly_sales|sales_totals)");


    private static final String RESTRICTED_USER = "reader";

    /** The schemas of each fixture that has a golden file of the default options. */
    static final Map<String, List<String>> DEFAULTS_FIXTURES = new LinkedHashMap<>();

    static {
        DEFAULTS_FIXTURES.put("app", SCHEMAS);
        DEFAULTS_FIXTURES.put("floats", List.of("floats"));
        DEFAULTS_FIXTURES.put("legacy", List.of("legacy"));
        DEFAULTS_FIXTURES.put("original", List.of("original"));
        DEFAULTS_FIXTURES.put("reloaded", List.of("reloaded"));
        DEFAULTS_FIXTURES.put("reloaded-without-sql-mode", List.of("reloaded_without_sql_mode"));
        DEFAULTS_FIXTURES.put("extras", List.of("extras"));
        DEFAULTS_FIXTURES.put("definers", List.of("definers"));
        DEFAULTS_FIXTURES.put("zero-dates", List.of("zero_dates"));
        DEFAULTS_FIXTURES.put("views-on-views", List.of("views_on_views"));
        DEFAULTS_FIXTURES.put("table-facts", List.of("table_facts"));
        DEFAULTS_FIXTURES.put("gipk", List.of("gipk"));
    }

    /** The account that the definer mode {@code REWRITE} writes in the golden files. */
    private static final String REWRITTEN_DEFINER = "app@%";

    private MySQLContainer container;

    /** An empty server of the same image, which the files of the source load into with the {@code mysql} client. */
    private MySQLContainer target;

    /** The image to test, pinned to a patch version. */
    abstract String image();

    /**
     * One dump.
     *
     * @param fixture the fixture, the directory of the golden file
     * @param optionsId names the options, the golden file
     * @param session who dumps, in which session
     */
    record Case(String fixture, String optionsId, LoadOptions load, RenderOptions render, Session session)
    {

        static Case of(String fixture, String optionsId, LoadOptions.Builder load, RenderOptions.Builder render)
        {
            return new Case(fixture, optionsId, load.build(), render.build(), Session.ROOT);
        }
    }

    /** Who dumps, and how the connection sets up its session. */
    enum Session
    {
        ROOT,

        /** The user who may not see the bodies of routines. */
        RESTRICTED,

        /**
         * Root in a session that starts with {@code show_gipk_in_create_table_and_information_schema} off, as on a server whose global value is off. The
         * server of the tests keeps MySQL's default, on.
         */
        ROOT_HIDING_GIPK,
    }

    /** The kinds that jooq-schema-snapshot loads. */
    static final Set<ObjectKind> JOOQ_KINDS = EnumSet.of(ObjectKind.SCHEMA, ObjectKind.TYPE, ObjectKind.DOMAIN, ObjectKind.SEQUENCE, ObjectKind.TABLE, ObjectKind.FUNCTION,
        ObjectKind.PROCEDURE, ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW);

    /**
     * The views and routines in the modes, with column annotations above every view, and otherwise the options that jooq-schema-snapshot renders its
     * snapshots with: annotations, no {@code AUTO_INCREMENT} counters and no definers, and its own message in the placeholder of a procedure.
     */
    static RenderOptions.Builder render(CodeMode views, CodeMode routines)
    {
        return RenderOptions.builder().order(RenderOrder.CANONICAL).fullAggregates(false).viewOptions(false).sequenceOptions(false).typedTables(false).notNullConstraints(false)
            .foreignServerOptions(false).extensionVersions(false).sessionPreamble(false)
            .separateConstraints(false).inheritedColumns(true).foreignTableOptions(false).systemObjects(true)
            .owners(false).grants(false).rowLevelSecurity(false).sequenceValues(false).storedSqlModes(false).databaseStatements(false)
            .dependencies(DependencyRenderMode.SKIP)
            .views(views).routines(routines).columnAnnotations(true).annotations(true).stripAutoIncrement(true).definer(DefinerMode.STRIP)
            .mysqlProcedurePlaceholderMessage("The jOOQ schema snapshot holds only the signature of this procedure");
    }

    /** Signatures of views and routines, with column annotations above every view. */
    static RenderOptions.Builder signatures()
    {
        return render(CodeMode.SIGNATURES, CodeMode.SIGNATURES);
    }

    /**
     * The schemas, with the load options of jooq-schema-snapshot: an object whose definition the user may not read is loaded with its signature, and the
     * objects that only the views need are not loaded.
     */
    static LoadOptions.Builder schemas(List<String> schemas)
    {
        return LoadOptions.builder().schemas(schemas).kinds(JOOQ_KINDS).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).dependencies(DependencyLoadMode.IGNORE);
    }

    static LoadOptions.Builder schemas(String... schemas)
    {
        return schemas(List.of(schemas));
    }

    /**
     * The views that get column annotations in the case {@code views-full_header-when-needed}: the computed ones, and the ones with a {@code bit} column,
     * whose default MySQL reports differently through a view in 8.4 and in 9.7.
     */
    private static boolean computedOrBitView(View view)
    {
        return COMPUTED_VIEWS.stream().anyMatch(pattern -> Pattern.matches(pattern, view.name().toString()))
            || view.columns().stream().anyMatch(column -> column.type().name().name().equals("bit"));
    }

    /** Every dump of this image. */
    List<Case> cases()
    {
        List<Case> cases = new ArrayList<>(List.of(
            Case.of("app", "defaults", schemas(SCHEMAS), signatures()),
            Case.of("app", "views-full_header-always", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.SIGNATURES)),
            Case.of("app", "views-full_header-when-needed", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.SIGNATURES).columnAnnotations(MySqlGoldenSuite::computedOrBitView)),
            Case.of("app", "views-full_header-never", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.SIGNATURES).columnAnnotations(false)),
            Case.of("app", "header-never_excludes-computed-views", schemas(SCHEMAS).excludes(COMPUTED_VIEWS), render(CodeMode.FULL, CodeMode.SIGNATURES).columnAnnotations(false)),
            Case.of("app", "views-none", schemas(SCHEMAS), render(CodeMode.NONE, CodeMode.SIGNATURES)),
            Case.of("app", "routines-full", schemas(SCHEMAS), render(CodeMode.SIGNATURES, CodeMode.FULL)),
            Case.of("app", "routines-none", schemas(SCHEMAS), render(CodeMode.SIGNATURES, CodeMode.NONE)),
            Case.of("app", "routines-full_views-full", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.FULL)),
            Case.of("app", "routines-full_views-full_excludes-ansi", schemas(SCHEMAS).excludes("app\\.ansi"), render(CodeMode.FULL, CodeMode.FULL)),
            Case.of("app", "routines-none_views-full", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.NONE)),
            Case.of("app", "routines-none_views-full_schema-app", schemas("app"), render(CodeMode.FULL, CodeMode.NONE)),
            Case.of("app", "views-full_strip-table-options", schemas(SCHEMAS), render(CodeMode.FULL, CodeMode.SIGNATURES).stripTableOptions(true)),
            Case.of("app", "connection-database", LoadOptions.builder().kinds(JOOQ_KINDS).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES), signatures()),
            Case.of("app", "schema-app-reporting", schemas("app_reporting"), signatures()),
            Case.of("app", "routines-none_excludes-flyway-and-app-reporting", schemas(SCHEMAS).excludes("app\\.flyway_schema_history", "app_reporting\\..*"),
                render(CodeMode.SIGNATURES, CodeMode.NONE)),
            Case.of("app", "includes-order-and-recalculate_excludes-totals-and-labels",
                schemas(SCHEMAS).includes("app\\.(order.*|recalculate)").excludes("app\\.(order_totals|orderLabels)"), signatures()),
            new Case("app", "restricted-user", schemas("app").build(), signatures().build(), Session.RESTRICTED),
            Case.of("floats", "defaults", schemas("floats"), signatures()),
            Case.of("legacy", "defaults", schemas("legacy"), signatures()),
            Case.of("legacy", "schemas-app-and-legacy", schemas("app", "legacy"), signatures()),
            Case.of("original", "defaults", schemas("original"), signatures()),
            Case.of("reloaded", "defaults", schemas("reloaded"), signatures()),
            Case.of("reloaded-without-sql-mode", "defaults", schemas("reloaded_without_sql_mode"), signatures()),
            Case.of("extras", "routines-none_views-full", schemas("extras"), render(CodeMode.FULL, CodeMode.NONE)),
            Case.of("extras", "routines-none_views-full_schemas-app-and-extras", schemas("app", "extras"), render(CodeMode.FULL, CodeMode.NONE)),
            Case.of("definers", "routines-full_views-full", schemas("definers"), render(CodeMode.FULL, CodeMode.FULL)),
            Case.of("definers", "schema-dump-defaults_definer-strip", LoadOptions.builder().schemas("definers"), RenderOptions.builder().definer(DefinerMode.STRIP)),
            Case.of("definers", "schema-dump-defaults_definer-rewrite", LoadOptions.builder().schemas("definers"),
                RenderOptions.builder().definer(DefinerMode.REWRITE, REWRITTEN_DEFINER)),
            Case.of("definers", "schema-dump-defaults_without-stored-sql-modes", LoadOptions.builder().schemas("definers"), RenderOptions.builder().storedSqlModes(false))));
        for (Map.Entry<String, List<String>> fixture : DEFAULTS_FIXTURES.entrySet()) {
            cases.add(Case.of(fixture.getKey(), "schema-dump-defaults", LoadOptions.builder().schemas(fixture.getValue()), RenderOptions.builder()));
        }
        // Each mode of the generated invisible primary keys in a session that shows them and in one that hides them.
        for (GeneratedInvisiblePrimaryKeyMode mode : GeneratedInvisiblePrimaryKeyMode.values()) {
            for (Session session : List.of(Session.ROOT, Session.ROOT_HIDING_GIPK)) {
                cases.add(new Case("gipk", "gipk-" + mode.name().toLowerCase(Locale.ROOT) + (session == Session.ROOT ? "_session-shows-gipk" : "_session-hides-gipk"),
                    LoadOptions.builder().schemas("gipk").generatedInvisiblePrimaryKeys(mode).build(), RenderOptions.defaults(), session));
            }
        }
        return cases;
    }

    /** The fixture files that only this version of MySQL loads after the shared ones, in order. */
    List<String> extraFixtures()
    {
        return List.of();
    }

    /** The fixture files that only this version of MySQL loads right after the fixture schema and its routines, in order. */
    List<String> fixtureExtensions()
    {
        return List.of();
    }

    /** A server of the image whose event scheduler is off, so the events of the fixtures and of the files never run. Not started. */
    private MySQLContainer server()
    {
        MySQLContainer server = new MySQLContainer(DockerImageName.parse(image()).asCompatibleSubstituteFor("mysql"));
        server.withTmpFs(Map.of("/var/lib/mysql", "rw"));
        server.withLabel("purpose", "schema-dump-golden-test");
        server.withCommand("--event-scheduler=OFF");
        return server;
    }

    @BeforeAll
    void startTheDatabaseWithTheFixtures() throws Exception
    {
        container = server();
        container.withDatabaseName("app");
        target = server();
        container.start();
        target.start();
        try (Connection connection = root(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE `app_reporting`");
            load(statement, "schema");
            String routines = resource("/fixture/routines.sql");
            for (String sql : routines.split("\n//\n")) {
                String withoutComments = sql.lines().dropWhile(line -> line.startsWith("--") || line.isEmpty()).collect(Collectors.joining("\n"));
                if (withoutComments.isEmpty()) {
                    continue;
                }
                // A view resolves an unqualified function in the connection's current database.
                connection.setCatalog(withoutComments.startsWith("CREATE VIEW `app_reporting`") ? "app_reporting" : "app");
                try (Statement inCatalog = connection.createStatement()) {
                    inCatalog.execute(withoutComments);
                }
            }
            connection.setCatalog("app");
            for (String fixture : fixtureExtensions()) {
                load(statement, fixture);
            }
            for (String fixture : List.of("floats", "legacy", "original")) {
                load(statement, fixture);
            }
            String mysqldump = mysqldump("--skip-triggers --set-gtid-purged=OFF original");
            reload(statement, "reloaded", mysqldump);
            reload(statement, "reloaded_without_sql_mode", mysqldump.replace(", SQL_MODE='NO_AUTO_VALUE_ON_ZERO'", ""));
            load(statement, "extras");
            load(statement, "definers");
            load(statement, "zero-dates");
            load(statement, "views-on-views");
            load(statement, "table-facts");
            load(statement, "gipk");
            for (String fixture : extraFixtures()) {
                load(statement, fixture);
            }
            statement.execute("CREATE USER '" + RESTRICTED_USER + "'@'%' IDENTIFIED BY '" + RESTRICTED_USER + "'");
            statement.execute("GRANT SELECT, EXECUTE ON `app`.* TO '" + RESTRICTED_USER + "'@'%'");
            statement.execute("GRANT SELECT, SHOW VIEW ON `definers`.* TO '" + RESTRICTED_USER + "'@'%'");
        }
        // The accounts that the files name as definers, which a file does not create.
        try (Connection connection = targetRoot(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE USER 'schema_dump_definer'@'localhost'");
        }
    }

    @Test
    void theEventSchedulerIsOffInBothServers() throws Exception
    {
        for (Connection connection : List.of(root(), targetRoot())) {
            try (connection; Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT @@GLOBAL.event_scheduler")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("OFF");
            }
        }
    }

    /**
     * Applies the file with the {@code mysql} client of the target, as root, and fails on its first error. The client takes no character set of its own:
     * the file's {@code SET NAMES} decides how the server reads it.
     */
    private void applyToTarget(String name, String file) throws Exception
    {
        String path = "/tmp/" + name + ".sql";
        target.copyFileToContainer(Transferable.of(file), path);
        ExecResult result = target.execInContainer(StandardCharsets.UTF_8, "sh", "-c", "MYSQL_PWD=" + target.getPassword() + " mysql -uroot < " + path);
        assertThat(result.getExitCode()).as("mysql < " + name + ":\n" + result.getStderr() + "\n" + result.getStdout()).isZero();
    }

    /** Drops every database of the target but MySQL's own, so the next file loads into an empty server. */
    private void resetTarget() throws SQLException
    {
        try (Connection connection = targetRoot(); Statement statement = connection.createStatement()) {
            List<String> databases = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery("SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME NOT IN " + SYSTEM_SCHEMAS)) {
                while (rs.next()) {
                    databases.add(rs.getString(1));
                }
            }
            // A foreign key of another database does not stop the drop.
            statement.execute("SET SESSION foreign_key_checks = 0");
            for (String database : databases) {
                statement.execute("DROP DATABASE `" + database.replace("`", "``") + "`");
            }
        }
    }

    private static final String SYSTEM_SCHEMAS = "('mysql', 'sys', 'information_schema', 'performance_schema')";

    /**
     * The file of every fixture, with all its schemas and the default options, loads with the {@code mysql} client into an empty server of the same image,
     * which renders the same file and has the same catalog. A second render of the fixture gives the same file too.
     */
    @TestFactory
    Stream<DynamicTest> everyFixtureLoadsIntoAnEmptyServerAndRendersTheSameFile()
    {
        DynamicTest listed = DynamicTest.dynamicTest("every other fixture is listed with its reason", () -> assertThat(extraFixtures())
            .filteredOn(fixture -> !DEFAULTS_FIXTURES.containsKey(fixture)).allSatisfy(fixture -> assertThat(NOT_ROUND_TRIPPED).containsKey(fixture)));
        return Stream.concat(Stream.of(listed), DEFAULTS_FIXTURES.entrySet().stream().map(fixture -> DynamicTest.dynamicTest(fixture.getKey(), () -> {
            LoadOptions load = LoadOptions.builder().schemas(fixture.getValue()).build();
            String rendered;
            List<String> sourceCatalog;
            try (Connection connection = root()) {
                rendered = dump(connection, load, RenderOptions.defaults());
                assertThat(dump(connection, load, RenderOptions.defaults())).as("a second render of " + fixture.getKey()).isEqualTo(rendered);
                sourceCatalog = catalog(connection, fixture.getValue());
            }
            assertThat(rendered).as("the render of " + fixture.getKey()).isNotBlank();
            resetTarget();
            applyToTarget(fixture.getKey(), rendered);
            try (Connection connection = targetRoot()) {
                List<String> targetCatalog = catalog(connection, fixture.getValue());
                if (VIEW_NULLABILITY_CHANGES.containsKey(fixture.getKey())) {
                    // The exception stays as narrow as its reason: the catalogs differ, and only in whether columns of views may be null.
                    assertThat(targetCatalog).as("the catalog of the loaded " + fixture.getKey()).isNotEqualTo(sourceCatalog);
                    Set<String> views = sourceCatalog.stream().filter(line -> line.startsWith("view ")).map(line -> String.join(" | ", List.of(line.substring(5).split(" \\| ")).subList(0, 2)))
                        .collect(Collectors.toSet());
                    assertThat(withoutViewNullability(targetCatalog, views)).as("the catalog of the loaded " + fixture.getKey() + " but where " + VIEW_NULLABILITY_CHANGES.get(fixture.getKey()))
                        .isEqualTo(withoutViewNullability(sourceCatalog, views));
                } else {
                    assertThat(targetCatalog).as("the catalog of the loaded " + fixture.getKey()).isEqualTo(sourceCatalog);
                }
                assertThat(dump(connection, load, RenderOptions.defaults())).as("the render of the loaded " + fixture.getKey()).isEqualTo(rendered);
            }
            // The comparison holds facts of every kind that the file states, so it does not pass on two empty lists.
            Map<String, List<String>> kinds = Map.of("table ", List.of("CREATE TABLE "), "column ", List.of("CREATE TABLE ", " VIEW "), "constraint ", List.of("PRIMARY KEY", "CONSTRAINT "),
                "index ", List.of("KEY "), "view ", List.of(" VIEW "), "routine ", List.of(" FUNCTION ", " PROCEDURE "), "trigger ", List.of(" TRIGGER "), "event ", List.of(" EVENT "));
            for (Map.Entry<String, List<String>> kind : kinds.entrySet()) {
                if (kind.getValue().stream().anyMatch(rendered::contains)) {
                    assertThat(sourceCatalog).as("the " + kind.getKey() + "facts of " + fixture.getKey()).anyMatch(line -> line.startsWith(kind.getKey()));
                }
            }
        })));
    }

    /**
     * The fixtures that do not round-trip, each with the reason. Only an image that loads one, see {@link #extraFixtures()}, checks that it is listed. The
     * {@code scripts} fixture exists on MySQL 9 only.
     */
    private static final Map<String, String> NOT_ROUND_TRIPPED = Map.of(
        "scripts", "its function is written in JavaScript, which the routine mode full refuses to dump, see aJavaScriptRoutineCannotBeDumpedInFull");

    /**
     * The fixtures whose views the loaded database derives other nullable columns for, while it means the same, each with the reason. A file creates its
     * views in the session's SQL mode, and MySQL keeps none of a view.
     */
    private static final Map<String, String> VIEW_NULLABILITY_CHANGES = Map.of(
        "reloaded", "mysqldump created its views in the SQL mode NO_AUTO_VALUE_ON_ZERO, in which MySQL derives that a computed column may not be null");

    /** The catalog lines with the nullability and default of the columns of the views, {@code schema | view}, left out. */
    private static List<String> withoutViewNullability(List<String> catalog, Set<String> views)
    {
        return catalog.stream().map(line -> {
            if (!line.startsWith("column ")) {
                return line;
            }
            List<String> fields = new ArrayList<>(List.of(line.substring("column ".length()).split(" \\| ", -1)));
            if (!views.contains(fields.get(0) + " | " + fields.get(1))) {
                return line;
            }
            fields.set(5, "?");
            fields.set(6, "?");
            return "column " + String.join(" | ", fields);
        }).toList();
    }

    /**
     * What {@code information_schema} says of the schemas beyond what a file states, one line per fact, sorted: per schema its character set and
     * collation; per table its engine, row format, collation, options and comment; per column its type, nullability, default, extra, character set,
     * collation, generation and comment; per constraint its type, enforcement, check, referenced table, rules and columns; per index column its place,
     * uniqueness, prefix, order, type, expression and visibility; per view its check option, security, definer and whether it is updatable; per routine,
     * trigger and event its SQL mode and definer, a trigger's place among the triggers of its table, timing and event, and an event's schedule.
     */
    private static List<String> catalog(Connection connection, List<String> schemas) throws SQLException
    {
        String in = schemas.stream().map(schema -> "'" + schema.replace("'", "''") + "'").collect(Collectors.joining(", ", "(", ")"));
        Map<String, String> queries = new LinkedHashMap<>();
        queries.put("schema", "SELECT SCHEMA_NAME, DEFAULT_CHARACTER_SET_NAME, DEFAULT_COLLATION_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME IN " + in);
        queries.put("table", "SELECT TABLE_SCHEMA, TABLE_NAME, TABLE_TYPE, ENGINE, ROW_FORMAT, TABLE_COLLATION, CREATE_OPTIONS, TABLE_COMMENT FROM information_schema.TABLES"
            + " WHERE TABLE_SCHEMA IN " + in);
        queries.put("column", "SELECT TABLE_SCHEMA, TABLE_NAME, COLUMN_NAME, ORDINAL_POSITION, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, EXTRA, CHARACTER_SET_NAME, COLLATION_NAME,"
            + " GENERATION_EXPRESSION, SRS_ID, COLUMN_COMMENT FROM information_schema.COLUMNS WHERE TABLE_SCHEMA IN " + in);
        queries.put("constraint", "SELECT tc.TABLE_SCHEMA, tc.TABLE_NAME, tc.CONSTRAINT_NAME, tc.CONSTRAINT_TYPE, tc.ENFORCED, cc.CHECK_CLAUSE, rc.UNIQUE_CONSTRAINT_SCHEMA,"
            + " rc.REFERENCED_TABLE_NAME, rc.UPDATE_RULE, rc.DELETE_RULE, (SELECT GROUP_CONCAT(CONCAT(k.COLUMN_NAME, '>', COALESCE(k.REFERENCED_COLUMN_NAME, '')) ORDER BY"
            + " k.ORDINAL_POSITION) FROM information_schema.KEY_COLUMN_USAGE k WHERE k.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA AND k.TABLE_NAME = tc.TABLE_NAME"
            + " AND k.CONSTRAINT_NAME = tc.CONSTRAINT_NAME) FROM information_schema.TABLE_CONSTRAINTS tc"
            + " LEFT JOIN information_schema.CHECK_CONSTRAINTS cc ON cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME"
            + " AND tc.CONSTRAINT_TYPE = 'CHECK'"
            + " LEFT JOIN information_schema.REFERENTIAL_CONSTRAINTS rc ON rc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA AND rc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME"
            + " AND rc.TABLE_NAME = tc.TABLE_NAME WHERE tc.TABLE_SCHEMA IN " + in);
        queries.put("index", "SELECT TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX, COLUMN_NAME, NON_UNIQUE, SUB_PART, COLLATION, INDEX_TYPE, EXPRESSION, IS_VISIBLE,"
            + " INDEX_COMMENT FROM information_schema.STATISTICS WHERE TABLE_SCHEMA IN " + in);
        queries.put("view", "SELECT TABLE_SCHEMA, TABLE_NAME, CHECK_OPTION, IS_UPDATABLE, SECURITY_TYPE, DEFINER FROM information_schema.VIEWS WHERE TABLE_SCHEMA IN " + in);
        queries.put("routine", "SELECT ROUTINE_SCHEMA, ROUTINE_NAME, ROUTINE_TYPE, SQL_MODE, DEFINER, SECURITY_TYPE, IS_DETERMINISTIC, SQL_DATA_ACCESS, ROUTINE_COMMENT"
            + " FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA IN " + in);
        queries.put("trigger", "SELECT TRIGGER_SCHEMA, TRIGGER_NAME, EVENT_OBJECT_TABLE, ACTION_TIMING, EVENT_MANIPULATION, ACTION_ORDER, SQL_MODE, DEFINER"
            + " FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA IN " + in);
        queries.put("event", "SELECT EVENT_SCHEMA, EVENT_NAME, DEFINER, TIME_ZONE, SQL_MODE, EVENT_TYPE, EXECUTE_AT, INTERVAL_VALUE, INTERVAL_FIELD, STARTS, ENDS, STATUS,"
            + " ON_COMPLETION, EVENT_COMMENT FROM information_schema.EVENTS WHERE EVENT_SCHEMA IN " + in);
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> query : queries.entrySet()) {
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(query.getValue())) {
                int columns = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    List<String> values = new ArrayList<>();
                    for (int i = 1; i <= columns; i++) {
                        values.add(String.valueOf(rs.getString(i)));
                    }
                    lines.add(query.getKey() + " " + String.join(" | ", values));
                }
            }
        }
        lines.sort(null);
        return lines;
    }

    /** Without the routines, a function that a view calls is a dependency object, which the file holds in full, but with the dependency mode skip. */
    @Test
    void aFunctionThatAViewCallsIsADependencyWithoutTheRoutines() throws Exception
    {
        try (Connection connection = root()) {
            SchemaModel model = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).build());

            assertThat(SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.NONE).annotations(true).build()))
                .contains("-- @not-generated\nUSE `app`;\nSET @saved_sql_mode = @@SESSION.sql_mode;", " FUNCTION `app`.`discount`(")
                .doesNotContain(" PROCEDURE ");
            assertThat(SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.NONE).dependencies(DependencyRenderMode.SKIP).build()))
                .doesNotContain(" FUNCTION ");
            assertThatThrownBy(() -> SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.NONE).dependencies(DependencyRenderMode.FAIL).build()))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessageContaining("the function app.discount, which the view app.order_labels needs");
        }
    }

    /** What MySQL's {@code EXTRA} column says of a column that the model holds, each piece once. */
    private static final Pattern EXTRA = Pattern.compile("(?i)auto_increment|DEFAULT_GENERATED|on update \\S+|STORED GENERATED|VIRTUAL GENERATED|INVISIBLE");

    /**
     * The columns, constraints and indexes of the tables of every fixture are what {@code information_schema} says, also as a user who sees only some
     * schemas, and the facts that the fixtures were written for are there: invisible columns, the generated invisible primary key, generated columns,
     * foreign key column lists, checks, and prefix and functional indexes.
     */
    @Test
    void theTableFactsAreWhatInformationSchemaSays() throws Exception
    {
        List<String> schemas = DEFAULTS_FIXTURES.values().stream().flatMap(List::stream).distinct().toList();
        String in = schemas.stream().map(schema -> "'" + schema + "'").collect(Collectors.joining(", ", "(", ")"));
        try (Connection connection = root()) {
            List<Table> tables = SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas).dependencies(DependencyLoadMode.IGNORE).build()).objects(Table.class);

            assertThat(tables.stream().flatMap(table -> table.columns().stream().map(column -> String.join("|", table.name().toString(), column.name().name(),
                column.type().sql(), String.valueOf(!column.notNull()), String.valueOf(column.defaultValue()), extra(column), String.valueOf(column.generationExpression()),
                String.valueOf(column.comment()), String.valueOf(column.type().characterSet()), String.valueOf(column.type().collation())))).sorted().toList())
                .isEqualTo(lines(connection, "SELECT CONCAT(c.TABLE_SCHEMA, '.', c.TABLE_NAME), c.COLUMN_NAME, c.COLUMN_TYPE, c.IS_NULLABLE = 'YES', c.COLUMN_DEFAULT, c.EXTRA,"
                    + " NULLIF(c.GENERATION_EXPRESSION, ''), NULLIF(c.COLUMN_COMMENT, ''), c.CHARACTER_SET_NAME, c.COLLATION_NAME FROM information_schema.COLUMNS c"
                    + " JOIN information_schema.TABLES t ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME AND t.TABLE_TYPE = 'BASE TABLE'"
                    + " WHERE c.TABLE_SCHEMA IN " + in, row -> {
                        row.set(3, String.valueOf("1".equals(row.get(3))));
                        Matcher pieces = EXTRA.matcher(row.get(5));
                        List<String> found = new ArrayList<>();
                        while (pieces.find()) {
                            found.add(pieces.group().toLowerCase(Locale.ROOT));
                        }
                        row.set(5, found.stream().sorted().collect(Collectors.joining(" ")));
                        if (found.contains("default_generated")) {
                            row.set(4, withoutCatalogEscapes(row.get(4)));
                        }
                        row.set(6, withoutCatalogEscapes(row.get(6)));
                    }));
            assertThat(tables.stream().flatMap(table -> table.constraints().stream().map(constraint -> String.join("|", table.name().toString(), constraint.name().name(),
                constraint.type().name(), constraint.columns().stream().map(Identifier::name).collect(Collectors.joining(",")), String.valueOf(constraint.referencedTable()),
                constraint.referencedColumns().stream().map(Identifier::name).collect(Collectors.joining(",")),
                constraint.type() == Table.ConstraintType.CHECK ? constraint.definition() : "-"))).sorted().toList())
                .isEqualTo(lines(connection, "SELECT CONCAT(tc.TABLE_SCHEMA, '.', tc.TABLE_NAME), tc.CONSTRAINT_NAME, REPLACE(REPLACE(tc.CONSTRAINT_TYPE, 'PRIMARY KEY',"
                    + " 'PRIMARY_KEY'), 'FOREIGN KEY', 'FOREIGN_KEY'), COALESCE((SELECT GROUP_CONCAT(k.COLUMN_NAME ORDER BY k.ORDINAL_POSITION) FROM"
                    + " information_schema.KEY_COLUMN_USAGE k WHERE k.TABLE_SCHEMA = tc.TABLE_SCHEMA AND k.TABLE_NAME = tc.TABLE_NAME AND k.CONSTRAINT_NAME = tc.CONSTRAINT_NAME"
                    + " AND (k.REFERENCED_TABLE_NAME IS NULL) = (tc.CONSTRAINT_TYPE <> 'FOREIGN KEY')), ''),"
                    + " (SELECT CONCAT(rc.UNIQUE_CONSTRAINT_SCHEMA, '.', rc.REFERENCED_TABLE_NAME) FROM information_schema.REFERENTIAL_CONSTRAINTS rc WHERE"
                    + " rc.CONSTRAINT_SCHEMA = tc.TABLE_SCHEMA AND rc.TABLE_NAME = tc.TABLE_NAME AND rc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME"
                    + " AND tc.CONSTRAINT_TYPE = 'FOREIGN KEY'),"
                    + " COALESCE((SELECT GROUP_CONCAT(k.REFERENCED_COLUMN_NAME ORDER BY k.ORDINAL_POSITION) FROM information_schema.KEY_COLUMN_USAGE k"
                    + " WHERE k.TABLE_SCHEMA = tc.TABLE_SCHEMA AND k.TABLE_NAME = tc.TABLE_NAME AND k.CONSTRAINT_NAME = tc.CONSTRAINT_NAME AND tc.CONSTRAINT_TYPE = 'FOREIGN KEY'), ''),"
                    + " COALESCE((SELECT CONCAT('CHECK (', cc.CHECK_CLAUSE, ')', IF(tc.ENFORCED = 'NO', ' NOT ENFORCED', '')) FROM information_schema.CHECK_CONSTRAINTS cc"
                    + " WHERE cc.CONSTRAINT_SCHEMA = tc.TABLE_SCHEMA AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME AND tc.CONSTRAINT_TYPE = 'CHECK'), '-')"
                    + " FROM information_schema.TABLE_CONSTRAINTS tc WHERE tc.TABLE_SCHEMA IN " + in, row -> row.set(6, withoutCatalogEscapes(row.get(6)))));
            assertThat(tables.stream().flatMap(table -> table.indexes().stream().map(index -> String.join("|", table.name().toString(), index.name().name(),
                index.parts().stream().map(part -> (part.column() == null ? "(" + part.expression() + ")" : Objects.requireNonNull(part.column()).name()
                    + (part.prefix() == null ? "" : "(" + part.prefix() + ")")) + (part.descending() ? " DESC" : "")).collect(Collectors.joining(",")),
                String.valueOf(index.unique()), String.valueOf(index.method()), String.valueOf(index.visible()), String.valueOf(index.comment())))).sorted().toList())
                .isEqualTo(lines(connection, "SELECT CONCAT(TABLE_SCHEMA, '.', TABLE_NAME), INDEX_NAME, GROUP_CONCAT(CONCAT(COALESCE(COLUMN_NAME, CONCAT('(', EXPRESSION, ')')),"
                    + " IF(SUB_PART IS NULL OR INDEX_TYPE = 'SPATIAL', '', CONCAT('(', SUB_PART, ')')), IF(COLLATION = 'D', ' DESC', '')) ORDER BY SEQ_IN_INDEX), MIN(NON_UNIQUE) = 0, MIN(INDEX_TYPE),"
                    + " MIN(IS_VISIBLE) = 'YES', NULLIF(MIN(INDEX_COMMENT), '') FROM information_schema.STATISTICS WHERE TABLE_SCHEMA IN " + in
                    + " GROUP BY TABLE_SCHEMA, TABLE_NAME, INDEX_NAME", row -> {
                        row.set(2, withoutCatalogEscapes(row.get(2)));
                        row.set(3, String.valueOf("1".equals(row.get(3))));
                        row.set(5, String.valueOf("1".equals(row.get(5))));
                    }));

            tables.forEach(MySqlGoldenSuite::assertFactsInShowCreateTable);

            Map<String, Table> byName = tables.stream().collect(Collectors.toMap(table -> table.name().toString(), table -> table));
            Table child = byName.get("table_facts.child");
            assertThat(child.constraints()).extracting(constraint -> constraint.name().name() + " " + constraint.type() + " " + names(constraint.columns()) + " "
                    + constraint.referencedTable() + " " + names(constraint.referencedColumns()))
                .containsExactly("PRIMARY PRIMARY_KEY id null ", "sn_fk UNIQUE p,q null ", "child_xyz FOREIGN_KEY z,y,x table_facts.parent a,b,c",
                    "sn_fk FOREIGN_KEY p table_facts.parent id", "child_note_quotes CHECK  null ");
            assertThat(child.constraints().getLast().definition()).isEqualTo("CHECK ((`note` <> _utf8mb4'it\\'s a \\\\ \"test\"')) NOT ENFORCED");
            Map<String, Column> childColumns = child.columns().stream().collect(Collectors.toMap(column -> column.name().name(), column -> column));
            assertThat(childColumns.get("tag").defaultValue()).isEqualTo("concat(_utf8mb4'a',_utf8mb4'b\\'c',_utf8mb4'd\\\\e')");
            assertThat(childColumns.get("note").defaultValue()).isEqualTo("it's");
            assertThat(child.indexes()).extracting(Index::definition).contains("SPATIAL KEY `child_g` (`g`)", "FULLTEXT KEY `child_body` (`body`)",
                "KEY `child_note_desc` (`note` DESC,`id`)", "KEY `child_hidden` (`q`)");
            assertThat(child.indexes()).filteredOn(index -> index.name().name().equals("child_hidden")).singleElement()
                .satisfies(index -> assertThat(index.visible()).isFalse());
            Table notes = byName.get("app_reporting.notes");
            assertThat(notes.columns().getFirst()).satisfies(column -> assertThat(column.name().name()).isEqualTo("my_row_id"))
                .satisfies(column -> assertThat(column.invisible()).isTrue()).satisfies(column -> assertThat(column.autoIncrement()).isTrue());
            assertThat(notes.constraints()).singleElement().satisfies(constraint -> assertThat(constraint.columns()).extracting(Identifier::name).containsExactly("my_row_id"));
            Map<String, Column> events = byName.get("app.events").columns().stream().collect(Collectors.toMap(column -> column.name().name(), column -> column));
            assertThat(events.get("seq")).satisfies(column -> assertThat(column.invisible() && column.autoIncrement()).isTrue());
            assertThat(events.get("name_length")).satisfies(column -> assertThat(column.generation()).isEqualTo(Column.Generation.STORED))
                .satisfies(column -> assertThat(column.invisible()).isTrue());
            assertThat(events.get("name_lower").generation()).isEqualTo(Column.Generation.VIRTUAL);
            assertThat(events.get("path")).satisfies(column -> assertThat(column.defaultExpression()).isTrue());
            Table orders = byName.get("app.orders");
            assertThat(orders.columns()).filteredOn(column -> column.name().name().equals("updated_at")).singleElement()
                .satisfies(column -> assertThat(column.onUpdate()).isEqualTo("CURRENT_TIMESTAMP(3)"));
            assertThat(orders.constraints()).filteredOn(constraint -> constraint.name().name().equals("orders_customer")).singleElement()
                .satisfies(constraint -> assertThat(constraint.columns()).extracting(Identifier::name).containsExactly("customer_id"))
                .satisfies(constraint -> assertThat(String.valueOf(constraint.referencedTable())).isEqualTo("app.customers"))
                .satisfies(constraint -> assertThat(constraint.referencedColumns()).extracting(Identifier::name).containsExactly("id"));
            assertThat(orders.indexes()).filteredOn(index -> index.name().name().equals("orders_note_prefix")).singleElement()
                .satisfies(index -> assertThat(index.parts()).singleElement().satisfies(part -> assertThat(part.prefix()).isEqualTo(20)))
                .satisfies(index -> assertThat(index.definition()).isEqualTo("KEY `orders_note_prefix` (`note`(20))"));
            assertThat(orders.indexes()).filteredOn(index -> index.name().name().equals("orders_note_lower")).singleElement()
                .satisfies(index -> assertThat(index.parts()).singleElement().satisfies(part -> assertThat(part.expression()).isEqualTo("lower(`note`)")));
            assertThat(byName.get("app.order_items").constraints()).filteredOn(constraint -> constraint.type() == Table.ConstraintType.CHECK).singleElement()
                .satisfies(constraint -> assertThat(constraint.definition()).isEqualTo("CHECK ((`quantity` > 0))"));
            assertThat(byName.get("app.order_items").columns()).filteredOn(column -> column.name().name().equals("total")).singleElement()
                .satisfies(column -> assertThat(column.generationExpression()).isEqualTo("(`quantity` * `unit_price`)"));
        }
        try (Connection connection = restricted()) {
            List<Table> tables = SchemaLoader.load(connection, schemas("app").build()).objects(Table.class);
            assertThat(tables).isNotEmpty().allSatisfy(table -> assertThat(table.columns()).isNotEmpty());
        }
    }

    /** The text that {@code information_schema} keeps of an expression, with its escapes of quotes and backslashes undone. */
    private static String withoutCatalogEscapes(String text)
    {
        return text.replaceAll("\\\\(.)", "$1");
    }

    private static String names(List<Identifier> identifiers)
    {
        return identifiers.stream().map(Identifier::name).collect(Collectors.joining(","));
    }

    /** Each fact of the table's columns, constraints and indexes is written in its {@code SHOW CREATE TABLE} statement as the model says. */
    private static void assertFactsInShowCreateTable(Table table)
    {
        String create = Objects.requireNonNull(table.showCreate());
        for (Column column : table.columns()) {
            String line = create.lines().filter(each -> each.startsWith("  " + column.name().sql() + " ")).findFirst().orElse("");
            assertThat(line).as(table.name() + " " + column.name()).isNotEmpty();
            if (column.defaultExpression() && column.defaultValue() != null && !Objects.requireNonNull(column.defaultValue()).startsWith("CURRENT_TIMESTAMP")) {
                assertThat(line).as(table.name() + " " + column.name()).contains("DEFAULT (" + column.defaultValue() + ")");
            }
            if (column.generationExpression() != null) {
                assertThat(line).as(table.name() + " " + column.name()).contains("GENERATED ALWAYS AS (" + column.generationExpression() + ")");
            }
            // The comment is the last part of the line, and may hold any text.
            String withoutComment = line.contains(" COMMENT '") ? line.substring(0, line.indexOf(" COMMENT '")) : line;
            assertThat(withoutComment.contains(" INVISIBLE")).as(table.name() + " " + column.name() + " invisible").isEqualTo(column.invisible());
            assertThat(withoutComment.contains(" AUTO_INCREMENT")).as(table.name() + " " + column.name() + " auto increment").isEqualTo(column.autoIncrement());
            if (column.onUpdate() != null) {
                assertThat(line).as(table.name() + " " + column.name()).contains(" ON UPDATE " + column.onUpdate());
            }
        }
        for (Table.Constraint constraint : table.constraints()) {
            String expected = switch (constraint.type()) {
                case PRIMARY_KEY, UNIQUE -> {
                    // The index of the key states its prefixes and expressions, which the constraint's columns leave out.
                    Index index = table.indexes().stream().filter(each -> each.name().equals(constraint.index())).findFirst().orElseThrow();
                    assertThat(index.parts().stream().map(Index.Part::column).filter(Objects::nonNull).toList()).as(table.name() + " " + constraint.name())
                        .isEqualTo(constraint.columns());
                    yield index.definition();
                }
                case FOREIGN_KEY -> {
                    ObjectName referenced = Objects.requireNonNull(constraint.referencedTable());
                    yield "CONSTRAINT " + constraint.name().sql() + " FOREIGN KEY " + constraint.columns().stream().map(Identifier::sql).collect(Collectors.joining(", ", "(", ")"))
                        + " REFERENCES " + (referenced.schema().equals(table.name().schema()) ? referenced.quotedName() : referenced.sql()) + " "
                        + constraint.referencedColumns().stream().map(Identifier::sql).collect(Collectors.joining(", ", "(", ")"));
                }
                default -> "CONSTRAINT " + constraint.name().sql() + " " + constraint.definition().replace(" NOT ENFORCED", "");
            };
            assertThat(create).as(table.name() + " " + constraint.name()).contains(expected);
        }
        for (Index index : table.indexes()) {
            assertThat(create).as(table.name() + " " + index.name()).contains("  " + index.definition());
        }
    }

    /** The pieces of MySQL's {@code EXTRA} that the column's facts stand for, sorted. */
    private static String extra(Column column)
    {
        List<String> pieces = new ArrayList<>();
        if (column.autoIncrement()) {
            pieces.add("auto_increment");
        }
        if (column.defaultExpression()) {
            pieces.add("default_generated");
        }
        if (column.onUpdate() != null) {
            pieces.add(("on update " + column.onUpdate()).toLowerCase(Locale.ROOT));
        }
        if (column.generation() != Column.Generation.NONE) {
            pieces.add(column.generation().name().toLowerCase(Locale.ROOT) + " generated");
        }
        if (column.invisible()) {
            pieces.add("invisible");
        }
        return pieces.stream().sorted().collect(Collectors.joining(" "));
    }

    /** The rows of the query, each column as text joined with {@code |}, after the change, sorted. */
    private static List<String> lines(Connection connection, String sql, Consumer<List<String>> change) throws SQLException
    {
        List<String> result = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            int columns = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                List<String> row = new ArrayList<>();
                for (int i = 1; i <= columns; i++) {
                    row.add(String.valueOf(rs.getString(i)));
                }
                change.accept(row);
                result.add(String.join("|", row));
            }
        }
        result.sort(null);
        return result;
    }

    /** The dependency mode fail names the table of another schema that a view of the extras fixture reads, with the edge to it. */
    @Test
    void theDependencyModeFailNamesTheTableThatAViewOfAnotherSchemaReads() throws Exception
    {
        try (Connection connection = root()) {
            SchemaModel model = SchemaLoader.load(connection, LoadOptions.builder().schemas("extras").build());

            assertThat(model.objects(Table.class)).filteredOn(DatabaseObject::dependency).extracting(table -> table.name().toString()).containsExactly("app.order_items");
            assertThatThrownBy(() -> SchemaRenderer.render(model, RenderOptions.builder().dependencies(DependencyRenderMode.FAIL).build()))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessageContaining("the table app.order_items, which the view extras.expensive needs")
                .satisfies(e -> assertThat(((SchemaRenderException) e).missingDependencies()).singleElement()
                    .satisfies(edge -> assertThat(edge.object().name().toString()).isEqualTo("extras.expensive"))
                    .satisfies(edge -> assertThat(edge.reference().name().toString()).isEqualTo("app.order_items")));
            assertThat(SchemaRenderer.render(model, RenderOptions.builder().dependencies(DependencyRenderMode.SKIP).build())).doesNotContain("CREATE TABLE `app`.`order_items`");
        }
    }

    /**
     * A fixture's model renders as two files, the first without the triggers and the second with only them, which load in that order with the
     * {@code mysql} client into an empty server: it has the catalog of the source, and renders as the source does in one file.
     */
    @TestFactory
    Stream<DynamicTest> theTriggersLoadFromAFileOfTheirOwnAfterTheRest()
    {
        return Stream.of("definers", "extras").map(fixture -> DynamicTest.dynamicTest(fixture, () -> {
            List<String> schemas = DEFAULTS_FIXTURES.get(fixture);
            LoadOptions load = LoadOptions.builder().schemas(schemas).build();
            SchemaModel model;
            List<String> sourceCatalog;
            try (Connection connection = root()) {
                model = SchemaLoader.load(connection, load);
                sourceCatalog = catalog(connection, schemas);
            }
            List<DatabaseObject> triggers = model.objects().stream().filter(Trigger.class::isInstance).toList();
            assertThat(triggers).as("the triggers of " + fixture).isNotEmpty();
            String rest = SchemaRenderer.render(new SchemaModel(model.dialect(), model.schemas(), model.objects().stream().filter(object -> !(object instanceof Trigger)).toList(), null),
                RenderOptions.defaults());
            String onlyTriggers = SchemaRenderer.render(new SchemaModel(model.dialect(), model.schemas(), triggers, null), RenderOptions.defaults());

            resetTarget();
            applyToTarget(fixture + "-rest", rest);
            applyToTarget(fixture + "-triggers", onlyTriggers);
            try (Connection connection = targetRoot()) {
                assertThat(catalog(connection, schemas)).as("the catalog of " + fixture + " loaded from two files").isEqualTo(sourceCatalog);
                assertThat(dump(connection, load, RenderOptions.defaults())).as("the render of " + fixture + " loaded from two files")
                    .isEqualTo(SchemaRenderer.render(model, RenderOptions.defaults()));
            }
        }));
    }

    /** Root on the target, without a current database, which {@link #resetTarget()} drops. */
    private Connection targetRoot() throws SQLException
    {
        return DriverManager.getConnection("jdbc:mysql://" + target.getHost() + ":" + target.getMappedPort(3306) + "/", "root", target.getPassword());
    }

    /**
     * A user without the {@code TRIGGER} and {@code EVENT} privileges loads a schema with triggers and an event: MySQL shows it none of them, so the model
     * has none, and the loader warns that {@code SHOW GRANTS} does not confirm the privileges, with how many triggers MySQL showed.
     */
    @Test
    void aUserWithoutTheTriggerAndEventPrivilegesLoadsWithoutThemAndAWarning() throws Exception
    {
        try (Connection connection = restricted(); Connection root = root()) {
            List<String> warnings = new ArrayList<>();
            SchemaModel restricted = loadWarning(warnings, () -> SchemaLoader.load(connection, LoadOptions.builder().schemas("definers")
                .unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build()));
            assertThat(restricted.objects(Table.class)).isNotEmpty();
            assertThat(restricted.objects()).noneMatch(object -> object instanceof Trigger || object instanceof Event);
            assertThat(warnings).anyMatch(warning -> warning.startsWith("SHOW GRANTS lists no TRIGGER privilege on the schema definers for this user")
                    && warning.contains("MySQL showed this user 0 triggers in the whole schema"))
                .anyMatch(warning -> warning.startsWith("SHOW GRANTS lists no EVENT privilege on the schema definers for this user"))
                .anyMatch(warning -> warning.startsWith("SHOW GRANTS lists no global SELECT privilege for this user"));

            warnings.clear();
            SchemaModel full = loadWarning(warnings, () -> SchemaLoader.load(root, LoadOptions.builder().schemas("definers").build()));
            assertThat(full.objects(Trigger.class)).hasSize(3);
            assertThat(full.objects(Event.class)).hasSize(2);
            assertThat(warnings).isEmpty();
        }
    }

    /**
     * A listener in the load options gets each warning with its kind, and nothing goes to the logger then; without one, the same messages go to the logger
     * named after the loader's class, at {@code WARNING}.
     */
    @Test
    void theWarningsGoToTheListenerOfTheLoadOptionsOrToTheLogger() throws Exception
    {
        try (Connection connection = restricted()) {
            List<LoadWarning> received = new ArrayList<>();
            List<String> logged = new ArrayList<>();
            loadWarning(logged, () -> SchemaLoader.load(connection, LoadOptions.builder().schemas("definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES)
                .warnings(received::add).build()));
            assertThat(logged).isEmpty();
            assertThat(received).extracting(LoadWarning::kind).containsExactlyInAnyOrder(LoadWarning.Kind.MISSING_TRIGGER_PRIVILEGE, LoadWarning.Kind.MISSING_EVENT_PRIVILEGE,
                LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE, LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE);

            List<LogRecord> records = new ArrayList<>();
            Handler handler = new Handler()
            {
                @Override
                public void publish(LogRecord record)
                {
                    records.add(record);
                }

                @Override
                public void flush()
                {
                }

                @Override
                public void close()
                {
                }
            };
            Logger logger = Logger.getLogger("org.framefork.schema.dump.internal.mysql.MySqlLoader");
            logger.addHandler(handler);
            try {
                SchemaLoader.load(connection, LoadOptions.builder().schemas("definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build());
            } finally {
                logger.removeHandler(handler);
            }
            assertThat(records).allSatisfy(record -> {
                assertThat(record.getLevel()).isEqualTo(Level.WARNING);
                assertThat(record.getLoggerName()).isEqualTo("org.framefork.schema.dump.internal.mysql.MySqlLoader");
            });
            assertThat(records).extracting(LogRecord::getMessage).containsExactlyInAnyOrderElementsOf(received.stream().map(LoadWarning::message).toList());
        }
    }

    /**
     * Without the global {@code SELECT}, the loader warns whenever the model holds the select of a view, also with the dependency mode ignore; without the
     * select of any view, it does not.
     */
    @Test
    void theGlobalSelectWarningComesWithTheSelectsOfViewsInEveryDependencyMode() throws Exception
    {
        for (DependencyLoadMode mode : DependencyLoadMode.values()) {
            assertThat(warningKinds(RESTRICTED_USER, LoadOptions.builder().schemas("definers").dependencies(mode)))
                .as(mode.name()).contains(LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE);
            assertThat(warningKinds(RESTRICTED_USER, LoadOptions.builder().schemas("definers").dependencies(mode).kinds(ObjectKind.TABLE)))
                .as(mode + " without views").doesNotContain(LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE);
        }
        assertThat(warningKinds("root", LoadOptions.builder().schemas("definers").dependencies(DependencyLoadMode.IGNORE))).isEmpty();
    }

    /**
     * A user with {@code SELECT} and {@code SHOW VIEW} on the schema alone, directly or from a role, gets a warning when the kinds hold functions or
     * procedures, as MySQL may hide routines from it; {@code EXECUTE} on the schema or the global {@code SHOW_ROUTINE} needs no warning, and neither does a
     * load without routines.
     */
    @Test
    void theRoutineWarningComesUnlessAPrivilegeShowsEveryRoutineOfTheSchema() throws Exception
    {
        LoadOptions.Builder functions = LoadOptions.builder().schemas("definers").kinds(ObjectKind.FUNCTION);
        assertThat(warningKinds(RESTRICTED_USER, functions)).containsExactly(LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE);
        assertThat(warningKinds(RESTRICTED_USER, LoadOptions.builder().schemas("definers").kinds(ObjectKind.TABLE, ObjectKind.VIEW)))
            .doesNotContain(LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE);
        assertThat(warningKinds(RESTRICTED_USER, LoadOptions.builder().schemas("app").kinds(ObjectKind.FUNCTION, ObjectKind.PROCEDURE))).isEmpty();
        withUser("role_routine_reader", List.of("CREATE ROLE 'view_reader_role'", "GRANT SELECT, SHOW VIEW ON `definers`.* TO 'view_reader_role'",
            "GRANT 'view_reader_role' TO {user}", "SET DEFAULT ROLE 'view_reader_role' TO {user}"), () -> {
            assertThat(warningKinds("role_routine_reader", functions)).containsExactly(LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE);
        }, "DROP ROLE 'view_reader_role'");
        withUser("show_routine_reader", List.of("GRANT SELECT, SHOW VIEW ON `definers`.* TO {user}", "GRANT SHOW_ROUTINE ON *.* TO {user}"), () -> {
            assertThat(warningKinds("show_routine_reader", functions)).isEmpty();
        });
        withUser("execute_reader", List.of("GRANT SELECT, SHOW VIEW, EXECUTE ON `definers`.* TO {user}"), () -> {
            assertThat(warningKinds("execute_reader", functions)).isEmpty();
        });
        withUser("global_select_reader", List.of("GRANT SELECT ON *.* TO {user}"), () -> {
            assertThat(warningKinds("global_select_reader", functions)).isEmpty();
        });
        // MySQL shows the user the schema, through SHOW VIEW, but none of its routines.
        withUser("revoked_routine_reader", List.of("SET GLOBAL partial_revokes = ON", "GRANT SELECT ON *.* TO {user}", "REVOKE SELECT ON `definers`.* FROM {user}",
            "GRANT SHOW VIEW ON `definers`.* TO {user}"), () -> {
            List<LoadWarning> received = new ArrayList<>();
            try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", "revoked_routine_reader",
                "revoked_routine_reader")) {
                SchemaModel model = SchemaLoader.load(connection, functions.unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).warnings(received::add).build());
                assertThat(model.objects(Routine.class)).isEmpty();
            }
            assertThat(received).singleElement().satisfies(warning -> {
                assertThat(warning.kind()).isEqualTo(LoadWarning.Kind.MISSING_ROUTINE_PRIVILEGE);
                assertThat(warning.schema()).isEqualTo("definers");
                assertThat(warning.object()).isNull();
            });
        }, "SET GLOBAL partial_revokes = OFF");
    }

    /** The kinds of the warnings of a load of signatures by the user, whose password is its name, or by root. */
    private List<LoadWarning.Kind> warningKinds(String user, LoadOptions.Builder options) throws SQLException
    {
        List<LoadWarning> received = new ArrayList<>();
        try (Connection connection = user.equals("root") ? root() : DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/",
            user, user)) {
            SchemaLoader.load(connection, options.unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).warnings(received::add).build());
        }
        return received.stream().map(LoadWarning::kind).toList();
    }

    /**
     * A listener that throws ends the load with its exception, and the loader sets the session variable back as after any failed load, also for an
     * {@link Error} such as the {@link AssertionError} of a test's listener.
     */
    @Test
    void aListenerThatThrowsEndsTheLoadAndLeavesTheSessionAsItWas() throws Exception
    {
        try (Connection connection = restricted()) {
            assertThat(showGipk(connection)).isEqualTo("1");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES)
                .generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.HIDE).warnings(warning -> {
                    throw new IllegalStateException("refused: " + warning.kind());
                }).build()))
                .isInstanceOf(IllegalStateException.class).hasMessageStartingWith("refused: ");
            assertThat(showGipk(connection)).isEqualTo("1");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES)
                .generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.HIDE).warnings(warning -> {
                    throw new AssertionError("failed: " + warning.kind());
                }).build()))
                .isInstanceOf(AssertionError.class).hasMessageStartingWith("failed: ");
            assertThat(showGipk(connection)).isEqualTo("1");
        }
    }

    /**
     * A view whose table was dropped needs a table that does not exist, which MySQL's catalog still lists as the view's table: the loader warns with the
     * table as the warning's object, also to a user with every privilege, and the model holds the view without the table.
     */
    @Test
    void aViewOfADroppedTableWarnsOfTheMissingDependency() throws Exception
    {
        try (Connection root = root(); Statement statement = root.createStatement()) {
            statement.execute("CREATE DATABASE `dangling`");
            try {
                statement.execute("CREATE TABLE `dangling`.`gone` (`id` int NOT NULL PRIMARY KEY)");
                statement.execute("CREATE VIEW `dangling`.`orphan` AS SELECT `id` FROM `dangling`.`gone`");
                statement.execute("DROP TABLE `dangling`.`gone`");
                List<LoadWarning> received = new ArrayList<>();
                SchemaModel model = SchemaLoader.load(root, LoadOptions.builder().schemas("dangling").warnings(received::add).build());
                assertThat(model.objects(View.class)).extracting(view -> view.name().name()).containsExactly("orphan");
                assertThat(model.objects(Table.class)).isEmpty();
                assertThat(received).singleElement().satisfies(warning -> {
                    assertThat(warning.kind()).isEqualTo(LoadWarning.Kind.HIDDEN_DEPENDENCY);
                    assertThat(warning.schema()).isEqualTo("dangling");
                    assertThat(warning.objectKind()).isEqualTo(ObjectKind.TABLE);
                    assertThat(warning.object()).isNotNull().satisfies(object -> assertThat(object.is("dangling", "gone")).isTrue());
                    assertThat(warning.message()).isEqualTo("The table dangling.gone, which a loaded object needs, does not exist or MySQL does not show it to this user, so"
                        + " the model leaves it out");
                });
            } finally {
                statement.execute("DROP DATABASE `dangling`");
            }
        }
    }

    /** A user whose {@code TRIGGER} privilege is on the table alone sees the triggers, and the warning says how many MySQL showed it. */
    @Test
    void aTableGrantOfTheTriggerPrivilegeWarnsWithTheTriggersItShows() throws Exception
    {
        withUser("table_trigger_reader", List.of("GRANT SELECT, TRIGGER ON `definers`.`items` TO {user}"), () -> {
            assertThat(privilegeLoad("table_trigger_reader", "definers")).satisfies(load -> {
                assertThat(load.triggers()).isEqualTo(3);
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 3 triggers in the whole schema");
            });
        });
    }

    /** A user who has the {@code TRIGGER} privilege from a default role loads every trigger without a warning. */
    @Test
    void theTriggerPrivilegeOfADefaultRoleNeedsNoWarning() throws Exception
    {
        withUser("default_role_reader", List.of("CREATE ROLE 'default_trigger_role'", "GRANT SELECT, TRIGGER ON `definers`.* TO 'default_trigger_role'",
            "GRANT 'default_trigger_role' TO {user}", "SET DEFAULT ROLE 'default_trigger_role' TO {user}"), () -> {
            assertAllTriggersWithoutAWarning(privilegeLoad("default_role_reader", "definers"));
        }, "DROP ROLE 'default_trigger_role'");
    }

    /** A user who has the {@code TRIGGER} privilege from a role that {@code activate_all_roles_on_login} activates loads every trigger without a warning. */
    @Test
    void theTriggerPrivilegeOfARoleActiveOnLoginNeedsNoWarning() throws Exception
    {
        withUser("login_role_reader", List.of("CREATE ROLE 'login_trigger_role'", "GRANT SELECT, TRIGGER ON `definers`.* TO 'login_trigger_role'",
            "GRANT 'login_trigger_role' TO {user}", "SET GLOBAL activate_all_roles_on_login = ON"), () -> {
            assertAllTriggersWithoutAWarning(privilegeLoad("login_role_reader", "definers"));
        }, "SET GLOBAL activate_all_roles_on_login = OFF", "DROP ROLE 'login_trigger_role'");
    }

    /** A user who has the {@code TRIGGER} privilege from a grant on a pattern of schemas loads every trigger without a warning. */
    @Test
    void theTriggerPrivilegeOfAWildcardSchemaGrantNeedsNoWarning() throws Exception
    {
        withUser("pattern_reader", List.of("GRANT SELECT, TRIGGER ON `defin%`.* TO {user}"), () -> {
            assertAllTriggersWithoutAWarning(privilegeLoad("pattern_reader", "definers"));
        });
    }

    /** A user whose global {@code TRIGGER} privilege is partially revoked from the schema sees none of its triggers, and the loader warns. */
    @Test
    void aPartialRevokeOfTheTriggerPrivilegeWarns() throws Exception
    {
        // The user goes before partial_revokes goes off, which MySQL refuses while an account has a partial revoke.
        withUser("revoked_reader", List.of("SET GLOBAL partial_revokes = ON", "GRANT SELECT, TRIGGER ON *.* TO {user}", "REVOKE TRIGGER ON `definers`.* FROM {user}"), () -> {
            assertThat(privilegeLoad("revoked_reader", "definers")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        }, "SET GLOBAL partial_revokes = OFF");
    }

    /**
     * A partial revoke of the global {@code SELECT} on one schema hides from the user the tables of that schema that a view of another schema reads, so the
     * loader warns as without the global {@code SELECT}; without the revoke, the model holds the table and the loader does not warn.
     */
    @Test
    void aPartialRevokeOfTheGlobalSelectWarnsOfTheTablesThatViewsRead() throws Exception
    {
        withUser("revoked_selector", List.of("SET GLOBAL partial_revokes = ON", "GRANT SELECT, SHOW VIEW ON *.* TO {user}", "REVOKE SELECT, SHOW VIEW ON `app`.* FROM {user}"), () -> {
            List<LoadWarning> received = new ArrayList<>();
            SchemaModel model;
            try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", "revoked_selector", "revoked_selector")) {
                model = SchemaLoader.load(connection, LoadOptions.builder().schemas("extras").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).warnings(received::add).build());
            }
            assertThat(model.objects(Table.class)).noneMatch(table -> table.name().is("app", "order_items"));
            assertThat(received).filteredOn(warning -> warning.kind() == LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE).singleElement().satisfies(warning -> {
                assertThat(warning.schema()).isNull();
                assertThat(warning.object()).isNull();
                assertThat(warning.message()).startsWith("SHOW GRANTS lists the global SELECT privilege for this user, but also a partial revoke of it on some schemas");
            });
        }, "SET GLOBAL partial_revokes = OFF");
        withUser("global_selector", List.of("GRANT SELECT, SHOW VIEW ON *.* TO {user}"), () -> {
            List<LoadWarning> received = new ArrayList<>();
            SchemaModel model;
            try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", "global_selector", "global_selector")) {
                model = SchemaLoader.load(connection, LoadOptions.builder().schemas("extras").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).warnings(received::add).build());
            }
            assertThat(model.objects(Table.class)).anyMatch(table -> table.name().is("app", "order_items"));
            assertThat(received).extracting(LoadWarning::kind).doesNotContain(LoadWarning.Kind.MISSING_GLOBAL_SELECT_PRIVILEGE);
        });
    }

    /**
     * A partial revoke in one role and a schema grant of the same privileges in another role, both active: MySQL merges the roles so that the schema grant
     * lifts the revoke. {@code SHOW GRANTS} lists no {@code REVOKE}, MySQL shows the user the triggers, and the loader does not warn. For a schema name with
     * {@code _}, see {@link #aPartialRevokeStaysBesideASchemaGrantOfAnotherRoleOnANameWithAnUnderscore()}.
     */
    @Test
    void aSchemaGrantOfAnotherRoleLiftsAPartialRevoke() throws Exception
    {
        withUser("two_roles_reader", List.of("SET GLOBAL partial_revokes = ON", "CREATE ROLE 'global_reader_role', 'schema_trigger_role'",
            "GRANT SELECT, TRIGGER, EVENT ON *.* TO 'global_reader_role'", "REVOKE TRIGGER, EVENT ON `definers`.* FROM 'global_reader_role'",
            "GRANT TRIGGER, EVENT ON `definers`.* TO 'schema_trigger_role'", "GRANT 'global_reader_role', 'schema_trigger_role' TO {user}",
            "SET DEFAULT ROLE 'global_reader_role', 'schema_trigger_role' TO {user}"), () -> {
            assertThat(showGrants("two_roles_reader")).noneMatch(line -> line.startsWith("REVOKE "));
            assertThat(privilegeLoad("two_roles_reader", "definers")).satisfies(load -> {
                assertAllTriggersWithoutAWarning(load);
                assertThat(load.eventWarnings()).isEmpty();
            });
        }, "DROP ROLE 'global_reader_role', 'schema_trigger_role'", "SET GLOBAL partial_revokes = OFF");
    }

    /**
     * MySQL takes the privileges of a schema from the first schema grant that matches it, so a grant without {@code TRIGGER} on the exact name, or on a
     * narrower pattern, hides the triggers that a broader pattern grants, and the loader warns.
     */
    @Test
    void aNarrowerSchemaGrantWithoutTheTriggerPrivilegeWarns() throws Exception
    {
        withUser("exact_reader", List.of("GRANT SELECT ON `definers`.* TO {user}", "GRANT SELECT, TRIGGER ON `defin%`.* TO {user}"), () -> {
            assertThat(privilegeLoad("exact_reader", "definers")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        });
        withUser("narrow_pattern_reader", List.of("GRANT SELECT ON `defin%`.* TO {user}", "GRANT SELECT, TRIGGER ON `d%`.* TO {user}"), () -> {
            assertThat(privilegeLoad("narrow_pattern_reader", "definers")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        });
    }

    /**
     * The same two roles on a schema whose name has {@code _}: {@code SHOW GRANTS} lists the schema grant and the revoke side by side, MySQL hides the
     * triggers and events, and the loader warns about both.
     */
    @Test
    void aPartialRevokeStaysBesideASchemaGrantOfAnotherRoleOnANameWithAnUnderscore() throws Exception
    {
        withUser("underscore_roles_reader", List.of("SET GLOBAL partial_revokes = ON", "CREATE DATABASE `shop_audit`",
            "CREATE TABLE `shop_audit`.`entries` (`id` int NOT NULL PRIMARY KEY)",
            "CREATE TRIGGER `shop_audit`.`entries_bi` BEFORE INSERT ON `shop_audit`.`entries` FOR EACH ROW SET NEW.id = NEW.id + 1",
            "CREATE ROLE 'audit_global_role', 'audit_schema_role'", "GRANT SELECT, TRIGGER, EVENT ON *.* TO 'audit_global_role'",
            "REVOKE TRIGGER, EVENT ON `shop_audit`.* FROM 'audit_global_role'", "GRANT TRIGGER, EVENT ON `shop_audit`.* TO 'audit_schema_role'",
            "GRANT 'audit_global_role', 'audit_schema_role' TO {user}", "SET DEFAULT ROLE 'audit_global_role', 'audit_schema_role' TO {user}"), () -> {
            assertThat(showGrants("underscore_roles_reader")).anyMatch(line -> line.startsWith("GRANT ") && line.contains(" ON `shop_audit`.* TO "))
                .anyMatch(line -> line.startsWith("REVOKE ") && line.contains(" ON `shop_audit`.* FROM "));
            assertThat(privilegeLoad("underscore_roles_reader", "shop_audit")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
                assertThat(load.eventWarnings()).singleElement().asString().startsWith("SHOW GRANTS lists no EVENT privilege on the schema shop_audit");
            });
        }, "DROP ROLE 'audit_global_role', 'audit_schema_role'", "DROP DATABASE `shop_audit`", "SET GLOBAL partial_revokes = OFF");
    }

    /**
     * Without {@code partial_revokes}, a grant on an escaped name such as {@code shop\_audit} does not decide alone for a user with an active role, even an
     * unrelated one: MySQL uses another pattern that matches, here one without {@code TRIGGER}, hides the triggers, and the loader warns.
     */
    @Test
    void anEscapedSchemaGrantDoesNotDecideAloneForAUserWithARole() throws Exception
    {
        withUser("escaped_role_reader", List.of("CREATE DATABASE `shop_audit`", "CREATE TABLE `shop_audit`.`entries` (`id` int NOT NULL PRIMARY KEY)",
            "CREATE TRIGGER `shop_audit`.`entries_bi` BEFORE INSERT ON `shop_audit`.`entries` FOR EACH ROW SET NEW.id = NEW.id + 1",
            "GRANT SELECT, TRIGGER ON `shop\\_audit`.* TO {user}", "GRANT SELECT ON `shop%`.* TO {user}", "CREATE ROLE 'unrelated_role'",
            "GRANT SELECT ON `app`.* TO 'unrelated_role'", "GRANT 'unrelated_role' TO {user}", "SET DEFAULT ROLE 'unrelated_role' TO {user}"), () -> {
            assertThat(privilegeLoad("escaped_role_reader", "shop_audit")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        }, "DROP ROLE 'unrelated_role'", "DROP DATABASE `shop_audit`");
    }

    /** Under {@code partial_revokes}, MySQL reads a backslash in a schema grant as itself, so a grant on {@code shop\_audit} is not one on {@code shop_audit}. */
    @Test
    void underPartialRevokesAnEscapedSchemaGrantIsNotOnTheSchema() throws Exception
    {
        withUser("escaped_reader", List.of("SET GLOBAL partial_revokes = ON", "CREATE DATABASE `shop_audit`", "CREATE TABLE `shop_audit`.`entries` (`id` int NOT NULL PRIMARY KEY)",
            "CREATE TRIGGER `shop_audit`.`entries_bi` BEFORE INSERT ON `shop_audit`.`entries` FOR EACH ROW SET NEW.id = NEW.id + 1",
            "GRANT SELECT ON *.* TO {user}", "GRANT TRIGGER ON `shop\\_audit`.* TO {user}"), () -> {
            assertThat(privilegeLoad("escaped_reader", "shop_audit")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        }, "DROP DATABASE `shop_audit`", "SET GLOBAL partial_revokes = OFF");
    }

    /** In a session with {@code ANSI_QUOTES}, {@code SHOW GRANTS} quotes names in double quotes, and the loader still reads a partial revoke and warns. */
    @Test
    void aPartialRevokeListedInDoubleQuotesWarns() throws Exception
    {
        withUser("ansi_reader", List.of("SET GLOBAL partial_revokes = ON", "GRANT SELECT, TRIGGER ON *.* TO {user}", "REVOKE TRIGGER ON `definers`.* FROM {user}"), () -> {
            assertThat(privilegeLoad("ansi_reader", "definers", "SET SESSION sql_mode = CONCAT(@@SESSION.sql_mode, ',ANSI_QUOTES')")).satisfies(load -> {
                assertThat(load.triggers()).isZero();
                assertThat(load.triggerWarnings()).singleElement().asString().contains("MySQL showed this user 0 triggers in the whole schema");
            });
        }, "SET GLOBAL partial_revokes = OFF");
    }

    /** What {@code SHOW GRANTS} lists for the user, whose password is its name, in a session of its own. */
    private List<String> showGrants(String user) throws SQLException
    {
        try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", user, user);
             Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SHOW GRANTS")) {
            List<String> lines = new ArrayList<>();
            while (rs.next()) {
                lines.add(rs.getString(1));
            }
            return lines;
        }
    }

    /** What a load of the triggers and events of a schema gives a user: the triggers in the model, and the warnings about each privilege. */
    private record PrivilegeLoad(int triggers, List<String> triggerWarnings, List<String> eventWarnings)
    {
    }

    private static void assertAllTriggersWithoutAWarning(PrivilegeLoad load)
    {
        assertThat(load.triggers()).isEqualTo(3);
        assertThat(load.triggerWarnings()).isEmpty();
    }

    /**
     * Loads the triggers and events of the schema as the user, whose password is its name, after the session statements. A session that changes the SQL
     * mode loads only the triggers and events, whose catalog rows the SQL mode does not change.
     */
    private PrivilegeLoad privilegeLoad(String user, String schema, String... session) throws Exception
    {
        try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", user, user)) {
            try (Statement statement = connection.createStatement()) {
                for (String sql : session) {
                    statement.execute(sql);
                }
            }
            Set<ObjectKind> kinds = session.length == 0 ? EnumSet.of(ObjectKind.SCHEMA, ObjectKind.TABLE, ObjectKind.TRIGGER, ObjectKind.EVENT)
                : EnumSet.of(ObjectKind.TRIGGER, ObjectKind.EVENT);
            List<String> warnings = new ArrayList<>();
            SchemaModel model = loadWarning(warnings, () -> SchemaLoader.load(connection, LoadOptions.builder().schemas(schema).kinds(kinds).build()));
            return new PrivilegeLoad(model.objects(Trigger.class).size(), warnings.stream().filter(warning -> warning.contains("TRIGGER privilege")).toList(),
                warnings.stream().filter(warning -> warning.contains("EVENT privilege")).toList());
        }
    }

    /** A load that collects the warnings of the MySQL loader. */
    @FunctionalInterface
    private interface Load
    {
        SchemaModel load() throws SQLException;
    }

    private static SchemaModel loadWarning(List<String> warnings, Load load) throws SQLException
    {
        Handler handler = new Handler()
        {
            @Override
            public void publish(LogRecord record)
            {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush()
            {
            }

            @Override
            public void close()
            {
            }
        };
        Logger logger = Logger.getLogger("org.framefork.schema.dump.internal.mysql.MySqlLoader");
        logger.addHandler(handler);
        try {
            return load.load();
        } finally {
            logger.removeHandler(handler);
        }
    }

    /** A test that throws. */
    @FunctionalInterface
    private interface Check
    {
        void run() throws Exception;
    }

    /**
     * Creates the user, whose password is its name, runs the statements as root with {@code {user}} replaced by the account, runs the check, and then drops
     * the user and runs the cleanup statements as root, also when a statement or the check fails.
     */
    private void withUser(String user, List<String> setup, Check check, String... cleanup) throws Exception
    {
        String account = "'" + user + "'@'%'";
        try (Connection root = root(); Statement statement = root.createStatement()) {
            statement.execute("CREATE USER " + account + " IDENTIFIED BY '" + user + "'");
        }
        try {
            try (Connection root = root(); Statement statement = root.createStatement()) {
                for (String sql : setup) {
                    statement.execute(sql.replace("{user}", account));
                }
            }
            check.run();
        } finally {
            try (Connection root = root(); Statement statement = root.createStatement()) {
                statement.execute("DROP USER " + account);
                for (String sql : cleanup) {
                    statement.execute(sql);
                }
            }
        }
    }

    @AfterAll
    void stopTheDatabase()
    {
        if (container != null) {
            container.stop();
        }
        if (target != null) {
            target.stop();
        }
    }

    @TestFactory
    Stream<DynamicTest> everyDumpEqualsItsGoldenFile()
    {
        GoldenFiles golden = new GoldenFiles(image().substring(image().indexOf(':') + 1));
        List<Case> cases = cases();
        Set<String> fileNames = new LinkedHashSet<>();
        for (Case each : cases) {
            assertThat(fileNames.add(GoldenFiles.fileName(each.fixture(), each.optionsId()))).as("a case of the same file " + each).isTrue();
        }
        return Stream.concat(
            cases.stream().map(each -> DynamicTest.dynamicTest(GoldenFiles.fileName(each.fixture(), each.optionsId()), () -> golden.check(each.fixture(), each.optionsId(), dump(each)))),
            Stream.of(DynamicTest.dynamicTest("no other golden files", () -> golden.checkNoOtherFiles(fileNames))));
    }

    @Test
    void aUserWhoMayNotSeeDefinitionsCannotLoadThemByDefault() throws Exception
    {
        try (Connection connection = restricted()) {
            // What the user may not read, as a load of signatures shows it, in the order of the message.
            Map<String, UnreadableDefinitionsException.UnreadableDefinition> expected = new TreeMap<>();
            for (DatabaseObject object : SchemaLoader.load(connection, schemas("app").build()).objects()) {
                if (!object.definitionReadable()) {
                    String privilege = object instanceof View ? "SHOW VIEW" : "SHOW_ROUTINE";
                    expected.put("the " + object.kind().name().toLowerCase(Locale.ROOT) + " " + object.name() + " (" + privilege + ")",
                        new UnreadableDefinitionsException.UnreadableDefinition(object.name(), object.kind(), List.of(privilege)));
                }
            }

            assertThat(expected.keySet()).contains("the procedure app.close_orders (SHOW_ROUTINE)", "the view app.order_totals (SHOW VIEW)", "the function app.recalculate (SHOW_ROUTINE)");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("app").build()))
                .isInstanceOf(SQLException.class)
                .hasMessage("MySQL does not show this user the definitions of " + String.join(", ", expected.keySet()) + ". Grant the user the privileges in parentheses,"
                    + " leave the objects out with the excludes or the kinds, or load them as signatures with the unreadable definitions mode signatures")
                .asInstanceOf(InstanceOfAssertFactories.throwable(UnreadableDefinitionsException.class))
                .extracting(UnreadableDefinitionsException::unreadableDefinitions, InstanceOfAssertFactories.list(UnreadableDefinitionsException.UnreadableDefinition.class))
                .containsExactlyElementsOf(expected.values());
        }
    }

    @Test
    void aUserWhoMayNotSeeDefinitionsLoadsTheKindsWithoutThem() throws Exception
    {
        LoadOptions tables = LoadOptions.builder().schemas("app").kinds(ObjectKind.SCHEMA, ObjectKind.TABLE).build();
        try (Connection connection = restricted(); Connection root = root()) {
            SchemaModel model = SchemaLoader.load(connection, tables);

            assertThat(model.objects()).isNotEmpty().allSatisfy(object -> assertThat(object).isInstanceOfAny(Schema.class, Table.class));
            assertThat(SchemaRenderer.render(model, signatures().build())).isEqualTo(dump(root, tables, signatures().build()));
        }
    }

    @Test
    void theKindsSelectWhatTheLoaderReads() throws Exception
    {
        try (Connection connection = root()) {
            SchemaModel views = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.VIEW).dependencies(DependencyLoadMode.IGNORE).build());
            SchemaModel functions = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.FUNCTION).dependencies(DependencyLoadMode.IGNORE).build());

            assertThat(views.objects()).isNotEmpty().allSatisfy(object -> assertThat(object).isInstanceOf(View.class));
            assertThat(functions.objects()).filteredOn(object -> !object.dependency()).isNotEmpty().allSatisfy(object -> assertThat(object).isInstanceOf(Routine.class))
                .allSatisfy(object -> assertThat(((Routine) object).type()).isEqualTo(Routine.Type.FUNCTION));
            assertThat(functions.objects()).filteredOn(DatabaseObject::dependency).allSatisfy(object -> assertThat(object).isInstanceOf(Schema.class));
            assertThat(SchemaRenderer.render(views, signatures().build())).isEqualTo(dump(connection, schemas(SCHEMAS).build(), render(CodeMode.SIGNATURES, CodeMode.NONE).build())
                .substring(dump(connection, schemas(SCHEMAS).build(), render(CodeMode.NONE, CodeMode.NONE).build()).length() + 1));
        }
    }

    @Test
    void routinesWithoutTheKindOfSchemasAreWrittenAsInAFullLoad() throws Exception
    {
        try (Connection connection = root()) {
            SchemaModel full = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).build());
            SchemaModel routines = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.FUNCTION, ObjectKind.PROCEDURE).build());
            SchemaModel fullRoutines = new SchemaModel(full.dialect(), full.schemas(), full.objects().stream().filter(object -> object instanceof Routine || object instanceof Schema).toList(), null);

            assertThat(routines.objects(Schema.class)).hasSize(2).allSatisfy(schema -> assertThat(schema.dependency()).isTrue());
            assertThat(SchemaRenderer.render(routines, signatures().build())).isEqualTo(SchemaRenderer.render(fullRoutines, signatures().build()));
            assertThat(SchemaRenderer.render(routines, RenderOptions.defaults())).isEqualTo(SchemaRenderer.render(fullRoutines, RenderOptions.defaults()));
        }
    }

    private Connection restricted() throws SQLException
    {
        return DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER);
    }

    @Test
    void aUserWhoMayNotSeeBodiesCannotDumpThemInFull() throws Exception
    {
        try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER)) {
            assertThatThrownBy(() -> dump(connection, schemas("app").build(), render(CodeMode.SIGNATURES, CodeMode.FULL).build()))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessageContaining("MySQL does not show this user the body of app.")
                .hasMessageContaining("SHOW_ROUTINE");
        }
    }

    @Test
    void aUserWhoMayNotSeeTheSelectsOfViewsCannotDumpThemInFull() throws Exception
    {
        try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER)) {
            assertThatThrownBy(() -> dump(connection, schemas("app").build(), render(CodeMode.FULL, CodeMode.SIGNATURES).build()))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessageContaining("MySQL does not show this user the definition of the view app.")
                .hasMessageContaining("SHOW VIEW");
        }
    }

    String dump(Case each) throws SQLException
    {
        try (Connection connection = switch (each.session()) {
            case ROOT -> root();
            case RESTRICTED -> restricted();
            case ROOT_HIDING_GIPK -> rootHidingGipk();
        }) {
            return dump(connection, each.load(), each.render());
        }
    }

    static String dump(Connection connection, LoadOptions load, RenderOptions render) throws SQLException
    {
        return SchemaRenderer.render(SchemaLoader.load(connection, load), render);
    }

    Connection root() throws SQLException
    {
        return DriverManager.getConnection(container.getJdbcUrl(), "root", container.getPassword());
    }

    /** Root in a session that starts with {@code show_gipk_in_create_table_and_information_schema} off, see {@link Session#ROOT_HIDING_GIPK}. */
    Connection rootHidingGipk() throws SQLException
    {
        String url = container.getJdbcUrl();
        return DriverManager.getConnection(url + (url.contains("?") ? "&" : "?") + "sessionVariables=" + SHOW_GIPK + "=OFF", "root", container.getPassword());
    }

    private static final String SHOW_GIPK = "show_gipk_in_create_table_and_information_schema";

    private static String showGipk(Connection connection) throws SQLException
    {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT @@SESSION." + SHOW_GIPK)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }

    /**
     * In every mode and session, the generated invisible primary key of {@code gipk.readings} is in the statement, the columns, the constraints, the
     * indexes and the {@code AUTO_INCREMENT} counter of the model, or in none of them: in the mode show, in the mode server when the session shows it, and
     * never in the mode hide. The invisible key that the statement of {@code gipk.sensors} creates is in every one.
     */
    @Test
    void theGeneratedInvisiblePrimaryKeyIsInEveryFactOfTheTableOrInNone() throws Exception
    {
        for (Session session : List.of(Session.ROOT, Session.ROOT_HIDING_GIPK)) {
            for (GeneratedInvisiblePrimaryKeyMode mode : GeneratedInvisiblePrimaryKeyMode.values()) {
                String as = mode + " in the session " + session;
                boolean shown = mode == GeneratedInvisiblePrimaryKeyMode.SHOW || (mode == GeneratedInvisiblePrimaryKeyMode.SERVER && session == Session.ROOT);
                List<Table> tables;
                try (Connection connection = session == Session.ROOT ? root() : rootHidingGipk()) {
                    tables = SchemaLoader.load(connection, LoadOptions.builder().schemas("gipk").generatedInvisiblePrimaryKeys(mode).build()).objects(Table.class);
                }
                Map<String, Table> byName = tables.stream().collect(Collectors.toMap(table -> table.name().toString(), table -> table));
                Table readings = byName.get("gipk.readings");
                assertThat(readings.columns()).as(as).extracting(column -> column.name().name())
                    .isEqualTo(shown ? List.of("my_row_id", "sensor", "taken_at", "value") : List.of("sensor", "taken_at", "value"));
                assertThat(readings.constraints()).as(as).extracting(constraint -> constraint.name().name())
                    .isEqualTo(shown ? List.of("PRIMARY", "readings_sensor_taken_at", "readings_sensor") : List.of("readings_sensor_taken_at", "readings_sensor"));
                assertThat(readings.indexes()).as(as).extracting(index -> index.name().name())
                    .isEqualTo(shown ? List.of("PRIMARY", "readings_sensor_taken_at", "readings_taken_at") : List.of("readings_sensor_taken_at", "readings_taken_at"));
                assertThat(readings.showCreate()).as(as).satisfies(create -> assertThat(create.contains("my_row_id")).isEqualTo(shown));
                assertThat(readings.autoIncrement()).as(as).isEqualTo(shown ? 3L : null);
                assertThat(byName.get("gipk.sensors").columns()).as(as).first().satisfies(column -> assertThat(column.name().name()).isEqualTo("id"))
                    .satisfies(column -> assertThat(column.invisible()).isTrue());
                tables.forEach(MySqlGoldenSuite::assertFactsInShowCreateTable);
            }
        }
    }

    /**
     * The mode server leaves the session variable as it is. The modes show and hide set it while they load and set it back after, also when the load
     * fails, here on the routines that the restricted user may not read.
     */
    @Test
    void theLoaderLeavesTheSessionAsItWas() throws Exception
    {
        for (Session session : List.of(Session.ROOT, Session.ROOT_HIDING_GIPK)) {
            try (Connection connection = session == Session.ROOT ? root() : rootHidingGipk()) {
                String before = showGipk(connection);
                assertThat(before).as(session.name()).isEqualTo(session == Session.ROOT ? "1" : "0");
                for (GeneratedInvisiblePrimaryKeyMode mode : GeneratedInvisiblePrimaryKeyMode.values()) {
                    SchemaLoader.load(connection, LoadOptions.builder().schemas("gipk").generatedInvisiblePrimaryKeys(mode).build());
                    assertThat(showGipk(connection)).as(mode + " in the session " + session).isEqualTo(before);
                }
            }
        }
        try (Connection connection = restricted()) {
            for (GeneratedInvisiblePrimaryKeyMode mode : GeneratedInvisiblePrimaryKeyMode.values()) {
                assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("app").generatedInvisiblePrimaryKeys(mode).build()))
                    .as(mode.name()).isInstanceOf(SQLException.class).hasMessageContaining("SHOW_ROUTINE");
                assertThat(showGipk(connection)).as(mode + " after a failed load").isEqualTo("1");
            }
        }
    }

    /**
     * A schema that the options name and that does not exist fails the load, which names every such schema; a schema that exists without objects loads
     * empty.
     */
    @Test
    void aMissingSchemaFailsTheLoadAndAnEmptyOneLoads() throws Exception
    {
        try (Connection connection = root(); Statement statement = connection.createStatement()) {
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("aap").build()))
                .isInstanceOf(SQLException.class).hasMessage("Cannot load the schema 'aap': it does not exist, or this user cannot see it");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("missing_one", "app", "missing_two").build()))
                .isInstanceOf(SQLException.class)
                .hasMessage("Cannot load the schemas 'missing_one', 'missing_two': each does not exist, or this user cannot see it");

            statement.execute("CREATE DATABASE `empty_schema`");
            try {
                assertThat(SchemaLoader.load(connection, LoadOptions.builder().schemas("empty_schema").build()).objects()).singleElement().isInstanceOf(Schema.class);
            } finally {
                statement.execute("DROP DATABASE `empty_schema`");
            }
        }
    }

    /** MySQL does not show a user a schema in which it has no privilege, so a load of that schema fails as a load of one that does not exist. */
    @Test
    void aSchemaInWhichTheUserHasNoPrivilegeFailsTheLoad() throws Exception
    {
        withUser("schemaless_reader", List.of("GRANT SELECT, SHOW VIEW ON `app`.* TO {user}"), () -> {
            try (Connection connection = DriverManager.getConnection("jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/", "schemaless_reader",
                "schemaless_reader")) {
                assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("app", "definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES)
                    .build()))
                    .isInstanceOf(SQLException.class).hasMessage("Cannot load the schema 'definers': it does not exist, or this user cannot see it");
                assertThat(SchemaLoader.load(connection, LoadOptions.builder().schemas("app").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build())
                    .objects(Table.class)).isNotEmpty();
            }
        });
    }

    /** Runs a fixture file one statement at a time, without its comment lines. */
    private static void load(Statement statement, String fixture) throws IOException, SQLException
    {
        for (String sql : resource("/fixture/" + fixture + ".sql").split(";\n")) {
            String withoutComments = sql.lines().filter(line -> !line.startsWith("--")).reduce("", (a, b) -> a + "\n" + b).strip();
            if (!withoutComments.isEmpty()) {
                statement.execute(withoutComments);
            }
        }
    }

    /** Creates the database and runs the script in it as one statement, as the README's way from a mysqldump file to a snapshot does. */
    private void reload(Statement statement, String database, String script) throws SQLException
    {
        statement.execute("CREATE DATABASE `" + database + "`");
        String url = "jdbc:mysql://" + container.getHost() + ":" + container.getMappedPort(3306) + "/" + database + "?allowMultiQueries=true";
        try (Connection multi = DriverManager.getConnection(url, "root", container.getPassword()); Statement all = multi.createStatement()) {
            all.execute(script);
        }
    }

    /** What the container's own {@code mysqldump --no-data} prints for root. */
    private String mysqldump(String arguments) throws Exception
    {
        ExecResult result = container.execInContainer(StandardCharsets.UTF_8, "sh", "-c",
            "MYSQL_PWD=" + container.getPassword() + " mysqldump -uroot --default-character-set=utf8mb4 --no-data " + arguments);
        assertThat(result.getExitCode()).as(arguments + ": " + result.getStderr()).isZero();
        return result.getStdout();
    }

    private static String resource(String path) throws IOException
    {
        try (InputStream in = MySqlGoldenSuite.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("No resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

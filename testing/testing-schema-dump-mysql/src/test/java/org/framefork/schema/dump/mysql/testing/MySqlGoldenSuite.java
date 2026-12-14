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
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DefinerMode;
import org.framefork.schema.dump.Event;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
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
     * @param restricted whether the restricted user dumps instead of root
     */
    record Case(String fixture, String optionsId, LoadOptions load, RenderOptions render, boolean restricted)
    {

        static Case of(String fixture, String optionsId, LoadOptions.Builder load, RenderOptions.Builder render)
        {
            return new Case(fixture, optionsId, load.build(), render.build(), false);
        }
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
            .owners(false).grants(false).rowLevelSecurity(false).sequenceValues(false).storedSqlModes(false)
            .views(views).routines(routines).columnAnnotations(true).annotations(true).stripAutoIncrement(true).definer(DefinerMode.STRIP)
            .mysqlProcedurePlaceholderMessage("The jOOQ schema snapshot holds only the signature of this procedure");
    }

    /** Signatures of views and routines, with column annotations above every view. */
    static RenderOptions.Builder signatures()
    {
        return render(CodeMode.SIGNATURES, CodeMode.SIGNATURES);
    }

    /** The schemas, with the load options of jooq-schema-snapshot: an object whose definition the user may not read is loaded with its signature. */
    static LoadOptions.Builder schemas(List<String> schemas)
    {
        return LoadOptions.builder().schemas(schemas).kinds(JOOQ_KINDS).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES);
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
            new Case("app", "restricted-user", schemas("app").build(), signatures().build(), true),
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
            for (String fixture : extraFixtures()) {
                load(statement, fixture);
            }
            statement.execute("CREATE USER '" + RESTRICTED_USER + "'@'%' IDENTIFIED BY '" + RESTRICTED_USER + "'");
            statement.execute("GRANT SELECT, EXECUTE ON `app`.* TO '" + RESTRICTED_USER + "'@'%'");
            statement.execute("GRANT SELECT ON `definers`.* TO '" + RESTRICTED_USER + "'@'%'");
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
     * The routines of the fixture schema, and the definers fixture with its triggers and event, load with the {@code mysql} client into an empty server,
     * each in its own SQL mode, and that server renders the same file. The {@code ansi} procedure keeps the SQL mode it was created in.
     */
    @Test
    void routinesTriggersAndEventsLoadWithTheMysqlClientInTheirOwnSqlModes() throws Exception
    {
        LoadOptions routines = LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.SCHEMA, ObjectKind.FUNCTION, ObjectKind.PROCEDURE).build();
        LoadOptions definers = LoadOptions.builder().schemas("definers").build();
        String routinesFile;
        String definersFile;
        try (Connection connection = root()) {
            routinesFile = dump(connection, routines, RenderOptions.defaults());
            definersFile = dump(connection, definers, RenderOptions.defaults());
        }
        try (Connection connection = targetRoot(); Statement statement = connection.createStatement()) {
            for (String schema : List.of("app", "app_reporting", "definers")) {
                statement.execute("CREATE DATABASE `" + schema + "`");
            }
        }
        applyToTarget("routines", routinesFile);
        applyToTarget("definers", definersFile);
        try (Connection connection = targetRoot()) {
            assertThat(dump(connection, routines, RenderOptions.defaults())).isEqualTo(routinesFile);
            assertThat(dump(connection, definers, RenderOptions.defaults())).isEqualTo(definersFile);
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT SQL_MODE FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = 'app' AND ROUTINE_NAME = 'ansi'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("ANSI_QUOTES,NO_BACKSLASH_ESCAPES");
            }
        }
    }

    /** Applies the file with the {@code mysql} client of the target, as root, in the character set utf8mb4, and fails on its first error. */
    private void applyToTarget(String name, String file) throws Exception
    {
        String path = "/tmp/" + name + ".sql";
        target.copyFileToContainer(Transferable.of(file), path);
        ExecResult result = target.execInContainer(StandardCharsets.UTF_8, "sh", "-c",
            "MYSQL_PWD=" + target.getPassword() + " mysql -uroot --default-character-set=utf8mb4 < " + path);
        assertThat(result.getExitCode()).as("mysql < " + name + ":\n" + result.getStderr() + "\n" + result.getStdout()).isZero();
    }

    private Connection targetRoot() throws SQLException
    {
        return DriverManager.getConnection(target.getJdbcUrl(), "root", target.getPassword());
    }

    /**
     * A user without the {@code TRIGGER} and {@code EVENT} privileges loads a schema with triggers and an event: MySQL shows it none of them, so the model
     * has none, and the loader warns that it cannot confirm the privileges.
     */
    @Test
    void aUserWithoutTheTriggerAndEventPrivilegesLoadsWithoutThemAndAWarning() throws Exception
    {
        List<String> warnings = new ArrayList<>();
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
        try (Connection connection = restricted(); Connection root = root()) {
            SchemaModel restricted = SchemaLoader.load(connection, LoadOptions.builder().schemas("definers").unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build());
            assertThat(restricted.objects(Table.class)).isNotEmpty();
            assertThat(restricted.objects()).noneMatch(object -> object instanceof Trigger || object instanceof Event);
            assertThat(warnings).anyMatch(warning -> warning.contains("the TRIGGER privilege on the schema definers"))
                .anyMatch(warning -> warning.contains("the EVENT privilege on the schema definers"));

            warnings.clear();
            SchemaModel full = SchemaLoader.load(root, LoadOptions.builder().schemas("definers").build());
            assertThat(full.objects(Trigger.class)).hasSize(3);
            assertThat(full.objects(Event.class)).hasSize(2);
            assertThat(warnings).isEmpty();
        } finally {
            logger.removeHandler(handler);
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
            // What the user may not read, as a load of signatures shows it.
            List<String> unreadable = SchemaLoader.load(connection, schemas("app").build()).objects().stream().filter(object -> !object.definitionReadable())
                .map(object -> object instanceof View ? "the view " + object.name() + " (SHOW VIEW)"
                    : "the " + object.kind().name().toLowerCase(Locale.ROOT) + " " + object.name() + " (SHOW_ROUTINE)")
                .sorted().toList();

            assertThat(unreadable).contains("the procedure app.close_orders (SHOW_ROUTINE)", "the view app.order_totals (SHOW VIEW)", "the function app.recalculate (SHOW_ROUTINE)");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("app").build()))
                .isInstanceOf(SQLException.class)
                .hasMessage("MySQL does not show this user the definitions of " + String.join(", ", unreadable) + ". Grant the user the privileges in parentheses, leave"
                    + " the objects out with the excludes or the kinds, or load them as signatures with the unreadable definitions mode signatures");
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
            SchemaModel views = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.VIEW).build());
            SchemaModel functions = SchemaLoader.load(connection, LoadOptions.builder().schemas(SCHEMAS).kinds(ObjectKind.FUNCTION).build());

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
            SchemaModel fullRoutines = new SchemaModel(full.dialect(), full.schemas(), full.objects().stream().filter(object -> object instanceof Routine || object instanceof Schema).toList());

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
        try (Connection connection = each.restricted() ? DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER) : root()) {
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

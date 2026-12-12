package org.framefork.schema.dump.mysql.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.framefork.schema.dump.DumpMode;
import org.framefork.schema.dump.DumpOptions;
import org.framefork.schema.dump.SchemaDumper;
import org.framefork.schema.dump.ViewColumnHeader;
import org.framefork.schema.dump.mysql.MySqlSchemaDumper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Dumps the fixtures of one MySQL image with every combination of options and compares each dump with its golden file, see {@link GoldenFiles}. A
 * subclass per image runs it.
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

    private final SchemaDumper dumper = new MySqlSchemaDumper();

    private MySQLContainer container;

    /** The image to test, pinned to a patch version. */
    abstract String image();

    /**
     * One dump.
     *
     * @param fixture the fixture, the directory of the golden file
     * @param optionsId names the options, the golden file
     * @param restricted whether the restricted user dumps instead of root
     */
    record Case(String fixture, String optionsId, DumpOptions options, boolean restricted)
    {

        static Case of(String fixture, String optionsId, DumpOptions.Builder options)
        {
            return new Case(fixture, optionsId, options.build(), false);
        }
    }

    /** Every dump of this image. */
    List<Case> cases()
    {
        List<Case> cases = new ArrayList<>(List.of(
            Case.of("app", "defaults", DumpOptions.builder().schemas(SCHEMAS)),
            Case.of("app", "views-full_header-always", DumpOptions.builder().schemas(SCHEMAS).views(DumpMode.FULL).viewColumnHeader(ViewColumnHeader.Mode.ALWAYS)),
            Case.of("app", "views-full_header-when-needed", DumpOptions.builder().schemas(SCHEMAS).views(DumpMode.FULL).viewColumnHeader(ViewColumnHeader.Mode.WHEN_NEEDED)),
            Case.of("app", "views-full_header-never", DumpOptions.builder().schemas(SCHEMAS).views(DumpMode.FULL).viewColumnHeader(ViewColumnHeader.Mode.NEVER)),
            Case.of("app", "header-never_excludes-computed-views", DumpOptions.builder().schemas(SCHEMAS).viewColumnHeader(ViewColumnHeader.Mode.NEVER).excludes(COMPUTED_VIEWS)),
            Case.of("app", "views-none", DumpOptions.builder().schemas(SCHEMAS).views(DumpMode.NONE)),
            Case.of("app", "routines-full", DumpOptions.builder().schemas(SCHEMAS).routines(DumpMode.FULL)),
            Case.of("app", "routines-none", DumpOptions.builder().schemas(SCHEMAS).routines(DumpMode.NONE)),
            Case.of("app", "routines-full_views-full", DumpOptions.builder().schemas(SCHEMAS).routines(DumpMode.FULL).views(DumpMode.FULL)),
            Case.of("app", "routines-full_views-full_excludes-ansi", DumpOptions.builder().schemas(SCHEMAS).routines(DumpMode.FULL).views(DumpMode.FULL).excludes("app\\.ansi")),
            Case.of("app", "routines-none_views-full", DumpOptions.builder().schemas(SCHEMAS).routines(DumpMode.NONE).views(DumpMode.FULL)),
            Case.of("app", "routines-none_views-full_schema-app", DumpOptions.builder().schemas("app").routines(DumpMode.NONE).views(DumpMode.FULL)),
            Case.of("app", "views-full_strip-table-options", DumpOptions.builder().schemas(SCHEMAS).views(DumpMode.FULL).dialectOption(MySqlSchemaDumper.STRIP_TABLE_OPTIONS, "true")),
            Case.of("app", "connection-database", DumpOptions.builder()),
            Case.of("app", "schema-app-reporting", DumpOptions.builder().schemas("app_reporting")),
            Case.of("app", "routines-none_excludes-flyway-and-app-reporting",
                DumpOptions.builder().schemas(SCHEMAS).excludes("app\\.flyway_schema_history", "app_reporting\\..*").routines(DumpMode.NONE)),
            Case.of("app", "includes-order-and-recalculate_excludes-totals-and-labels",
                DumpOptions.builder().schemas(SCHEMAS).includes("app\\.(order.*|recalculate)").excludes("app\\.(order_totals|orderLabels)")),
            new Case("app", "restricted-user", DumpOptions.builder().schemas("app").build(), true),
            Case.of("floats", "defaults", DumpOptions.builder().schemas("floats")),
            Case.of("legacy", "defaults", DumpOptions.builder().schemas("legacy")),
            Case.of("legacy", "schemas-app-and-legacy", DumpOptions.builder().schemas("app", "legacy")),
            Case.of("original", "defaults", DumpOptions.builder().schemas("original")),
            Case.of("reloaded", "defaults", DumpOptions.builder().schemas("reloaded")),
            Case.of("reloaded-without-sql-mode", "defaults", DumpOptions.builder().schemas("reloaded_without_sql_mode")),
            Case.of("extras", "routines-none_views-full", DumpOptions.builder().schemas("extras").routines(DumpMode.NONE).views(DumpMode.FULL)),
            Case.of("extras", "routines-none_views-full_schemas-app-and-extras", DumpOptions.builder().schemas("app", "extras").routines(DumpMode.NONE).views(DumpMode.FULL))));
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

    @BeforeAll
    void startTheDatabaseWithTheFixtures() throws Exception
    {
        container = new MySQLContainer(DockerImageName.parse(image()).asCompatibleSubstituteFor("mysql"));
        container.withDatabaseName("app");
        container.withTmpFs(Map.of("/var/lib/mysql", "rw"));
        container.withLabel("purpose", "schema-dump-golden-test");
        container.start();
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
            for (String fixture : extraFixtures()) {
                load(statement, fixture);
            }
            statement.execute("CREATE USER '" + RESTRICTED_USER + "'@'%' IDENTIFIED BY '" + RESTRICTED_USER + "'");
            statement.execute("GRANT SELECT, EXECUTE ON `app`.* TO '" + RESTRICTED_USER + "'@'%'");
        }
    }

    @AfterAll
    void stopTheDatabase()
    {
        if (container != null) {
            container.stop();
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
    void aUserWhoMayNotSeeBodiesCannotDumpThemInFull() throws Exception
    {
        try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER)) {
            assertThatThrownBy(() -> dumper.dump(connection, DumpOptions.builder().schemas("app").routines(DumpMode.FULL).build()))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("MySQL does not show this user the body of app.")
                .hasMessageContaining("SHOW_ROUTINE");
        }
    }

    String dump(Case each) throws SQLException
    {
        try (Connection connection = each.restricted() ? DriverManager.getConnection(container.getJdbcUrl(), RESTRICTED_USER, RESTRICTED_USER) : root()) {
            return dumper.dump(connection, each.options());
        }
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

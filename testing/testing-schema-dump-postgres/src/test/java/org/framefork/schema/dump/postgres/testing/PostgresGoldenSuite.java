package org.framefork.schema.dump.postgres.testing;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.framefork.schema.dump.DumpMode;
import org.framefork.schema.dump.DumpOptions;
import org.framefork.schema.dump.SchemaDumper;
import org.framefork.schema.dump.ViewColumnHeader;
import org.framefork.schema.dump.postgres.PostgresSchemaDumper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Dumps the fixtures of one PostgreSQL image with every combination of options and compares each dump with its golden file, see {@link GoldenFiles}. A
 * subclass per image runs it.
 *
 * <p>Every fixture is a file of its own, loaded into a database of its own, in a fixed order, into one container, before the first dump. A comment line
 * {@code -- schemas: <schema>, <schema>} names its schemas. The dumps run as the container's user, with the default {@code search_path}.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class PostgresGoldenSuite
{

    /** The schemas of a fixture whose file does not say otherwise. */
    private static final List<String> SCHEMAS = List.of("app", "app_reporting");

    private static final Pattern FIXTURE_SCHEMAS = Pattern.compile("^-- schemas: (.+)$", Pattern.MULTILINE);

    private static final String EXTENSION_OBJECTS = "postgres.extensionObjects";

    private final SchemaDumper dumper = new PostgresSchemaDumper();

    private PostgreSQLContainer container;

    /** The image to test, pinned to a patch version. */
    abstract String image();

    /** The names of the fixture files, in the order they load. {@code overloads} loads last, as it takes the OIDs of the cluster up to 100000. */
    List<String> fixtures()
    {
        return List.of("columns", "constraints", "extension-names", "extensions", "indexes", "names", "partitions", "routine-comments", "routines", "search-path",
            "search-path-routines", "sequences", "types", "views");
    }

    /**
     * One dump.
     *
     * @param fixture the fixture, the database and the directory of the golden file
     * @param optionsId names the options, the golden file
     * @param connectionSchema the schema the connection sets before the dump, or null to set none
     */
    record Case(String fixture, String optionsId, DumpOptions options, @Nullable String connectionSchema)
    {
    }

    /** How much of the code a dump holds, as each mode of views and each of routines. */
    private record Modes(String id, DumpMode views, DumpMode routines)
    {

        static List<Modes> all()
        {
            return List.of(new Modes("signatures", DumpMode.SIGNATURES, DumpMode.SIGNATURES), new Modes("full", DumpMode.FULL, DumpMode.FULL),
                new Modes("views-none", DumpMode.NONE, DumpMode.SIGNATURES), new Modes("routines-none", DumpMode.SIGNATURES, DumpMode.NONE));
        }
    }

    /** Every dump of this image. */
    List<Case> cases() throws IOException
    {
        List<Case> cases = new ArrayList<>();
        for (String fixture : allFixtures()) {
            for (Modes modes : Modes.all()) {
                cases.add(of(fixture, modes.id(), options(fixture, modes)));
            }
            cases.add(of(fixture, "full_extension-objects", options(fixture, Modes.all().get(1)).dialectOption(EXTENSION_OBJECTS, "true")));
        }
        for (Modes modes : Modes.all()) {
            if (!modes.id().equals("full")) {
                cases.add(of("extensions", modes.id() + "_extension-objects", options("extensions", modes).dialectOption(EXTENSION_OBJECTS, "true")));
            }
        }
        cases.add(of("extensions", "full_extension-objects-false", options("extensions", Modes.all().get(1)).dialectOption(EXTENSION_OBJECTS, "false")));
        cases.add(of("views", "header-never", DumpOptions.builder().schemas(schemas("views")).viewColumnHeader(ViewColumnHeader.Mode.NEVER)));
        cases.add(of("constraints", "signatures_excludes-customer", signatures("constraints").excludes("app\\.customer")));
        cases.add(of("sequences", "signatures_excludes-serials-shared-1-own-seq", signatures("sequences").excludes("app\\.(serials|shared_1|own_seq)")));
        cases.add(of("types", "signatures_excludes-state-amount-address-over-checked-day-counter", signatures("types").excludes("app\\.(state|amount|address|over_checked|day|counter)")));
        cases.add(of("routines", "signatures_excludes-over-over-rows-customers-span-reported-customer-view-state",
            signatures("routines").excludes("app\\.(over|over_rows|customers|span|reported|customer_view|state)")));
        cases.add(of("routines", "signatures_excludes-spans-address-customer-and-reporting-ids-multirange",
            signatures("routines").excludes("app\\.(spans|address|customer)|app_reporting\\.ids_multirange")));
        cases.add(of("routines", "signatures_excludes-reporting-ids-over-and-mixed-reported-multi", signatures("routines").excludes("app_reporting\\.(ids|over)|app\\.(mixed|reported_multi)")));
        cases.add(new Case("sequences", "connection-schema-app-reporting", DumpOptions.defaults(), "app_reporting"));
        return cases;
    }

    private List<String> allFixtures()
    {
        return Stream.concat(fixtures().stream(), Stream.of("overloads")).toList();
    }

    private static Case of(String fixture, String optionsId, DumpOptions.Builder options)
    {
        return new Case(fixture, optionsId, options.build(), null);
    }

    private static DumpOptions.Builder options(String fixture, Modes modes) throws IOException
    {
        return DumpOptions.builder().schemas(schemas(fixture)).routines(modes.routines()).views(modes.views());
    }

    private static DumpOptions.Builder signatures(String fixture) throws IOException
    {
        return options(fixture, Modes.all().getFirst());
    }

    @BeforeAll
    void startTheDatabaseWithTheFixtures() throws Exception
    {
        container = new PostgreSQLContainer(DockerImageName.parse(image()).asCompatibleSubstituteFor("postgres"));
        container.setWaitStrategy(Wait.forSuccessfulCommand("pg_isready --host=127.0.0.1"));
        container.withTmpFs(Map.of("/var/lib/postgresql", "rw"));
        container.withLabel("purpose", "schema-dump-golden-test");
        for (String file : List.of("tiny.control", "tiny--1.0.sql")) {
            container.withCopyToContainer(Transferable.of(resource("/extension/" + file)), "/usr/share/postgresql/" + image().replaceFirst("postgres:(\\d+).*", "$1") + "/extension/" + file);
        }
        container.start();
        for (String fixture : allFixtures()) {
            load(fixture, sql(fixture));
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
    Stream<DynamicTest> everyDumpEqualsItsGoldenFile() throws IOException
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

    String dump(Case each) throws SQLException
    {
        try (Connection connection = connection(each.fixture())) {
            if (each.connectionSchema() != null) {
                connection.setSchema(each.connectionSchema());
            }
            return dumper.dump(connection, each.options());
        }
    }

    private static List<String> schemas(String fixture) throws IOException
    {
        Matcher schemas = FIXTURE_SCHEMAS.matcher(sql(fixture));
        return schemas.find() ? List.of(schemas.group(1).split(", ")) : SCHEMAS;
    }

    private static String sql(String fixture) throws IOException
    {
        return resource("/fixture/" + fixture + ".sql");
    }

    private static String resource(String path) throws IOException
    {
        try (InputStream in = PostgresGoldenSuite.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("No resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void load(String database, String sql) throws SQLException
    {
        try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(), container.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + database + "\"");
        }
        // A connection that sends the text as it is. The driver otherwise splits it at each ;, also in the body of a function in SQL.
        try (Connection connection = DriverManager.getConnection(url(database) + "&preferQueryMode=simple", container.getUsername(), container.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private Connection connection(String database) throws SQLException
    {
        return DriverManager.getConnection(url(database), container.getUsername(), container.getPassword());
    }

    private String url(String database)
    {
        return container.getJdbcUrl().replace("/" + container.getDatabaseName() + "?", "/" + database + "?");
    }
}

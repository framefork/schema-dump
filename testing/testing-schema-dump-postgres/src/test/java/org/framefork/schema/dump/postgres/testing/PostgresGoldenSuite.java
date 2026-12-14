package org.framefork.schema.dump.postgres.testing;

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
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.DependencyLoadMode;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.SchemaLoader;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.SchemaRenderer;
import org.framefork.schema.dump.UnreadableDefinitionMode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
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

    /** The kinds that jooq-schema-snapshot loads. */
    static final Set<ObjectKind> JOOQ_KINDS = EnumSet.of(ObjectKind.SCHEMA, ObjectKind.TYPE, ObjectKind.DOMAIN, ObjectKind.SEQUENCE, ObjectKind.TABLE, ObjectKind.FUNCTION,
        ObjectKind.PROCEDURE, ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW);

    /** The schemas of a fixture whose file does not say otherwise. */
    private static final List<String> SCHEMAS = List.of("app", "app_reporting");

    private static final Pattern FIXTURE_SCHEMAS = Pattern.compile("^-- schemas: (.+)$", Pattern.MULTILINE);

    private PostgreSQLContainer container;

    /** The image to test, pinned to a patch version. */
    abstract String image();

    /** The names of the fixture files, in the order they load. {@code overloads} loads last, as it takes the OIDs of the cluster up to 100000. */
    List<String> fixtures()
    {
        return List.of("columns", "constraints", "extension-names", "extensions", "foreign-key-cycle", "indexes", "names", "partitions", "routine-comments", "routines", "rules",
            "search-path", "search-path-routines", "sequence-values", "sequences", "shipped-extension", "triggers", "types", "views");
    }

    /**
     * One dump: a load and a render.
     *
     * @param fixture the fixture, the database and the directory of the golden file
     * @param optionsId names the options, the golden file
     * @param connectionSchema the schema the connection sets before the load, or null to set none
     */
    record Case(String fixture, String optionsId, LoadOptions load, RenderOptions render, @Nullable String connectionSchema)
    {
    }

    /**
     * How much of the code a dump holds, as each mode of views and each of routines, with a column annotation above every view, and with the annotations
     * that jooq-schema-snapshot renders its snapshots with.
     */
    private record Modes(String id, CodeMode views, CodeMode routines)
    {

        static final Modes SIGNATURES = new Modes("signatures", CodeMode.SIGNATURES, CodeMode.SIGNATURES);
        static final Modes FULL = new Modes("full", CodeMode.FULL, CodeMode.FULL);

        static List<Modes> all()
        {
            return List.of(SIGNATURES, FULL, new Modes("views-none", CodeMode.NONE, CodeMode.SIGNATURES), new Modes("routines-none", CodeMode.SIGNATURES, CodeMode.NONE));
        }

        RenderOptions render()
        {
            return jooqProfile().views(views).routines(routines).columnAnnotations(true).annotations(true).build();
        }
    }

    /** Every dump of this image. */
    List<Case> cases() throws IOException
    {
        List<Case> cases = new ArrayList<>();
        for (String fixture : allFixtures()) {
            for (Modes modes : Modes.all()) {
                cases.add(of(fixture, modes.id(), load(fixture), modes));
            }
            cases.add(of(fixture, "full_extension-objects", load(fixture).extensionObjects(true), Modes.FULL));
        }
        for (Modes modes : Modes.all()) {
            if (!modes.equals(Modes.FULL)) {
                cases.add(of("extensions", modes.id() + "_extension-objects", load("extensions").extensionObjects(true), modes));
            }
        }
        cases.add(of("extensions", "full_extension-objects-false", load("extensions").extensionObjects(false), Modes.FULL));
        cases.add(new Case("views", "header-never", load("views").build(),
            jooqProfile().views(CodeMode.FULL).routines(CodeMode.SIGNATURES).annotations(true).build(), null));
        cases.add(of("constraints", "signatures_excludes-customer", load("constraints").excludes("app\\.customer"), Modes.SIGNATURES));
        cases.add(of("sequences", "signatures_excludes-serials-shared-1-own-seq", load("sequences").excludes("app\\.(serials|shared_1|own_seq)"), Modes.SIGNATURES));
        cases.add(of("types", "signatures_excludes-state-amount-address-over-checked-day-counter", load("types").excludes("app\\.(state|amount|address|over_checked|day|counter)"),
            Modes.SIGNATURES));
        cases.add(of("routines", "signatures_excludes-over-over-rows-customers-span-reported-customer-view-state",
            load("routines").excludes("app\\.(over|over_rows|customers|span|reported|customer_view|state)"), Modes.SIGNATURES));
        cases.add(of("routines", "signatures_excludes-spans-address-customer-and-reporting-ids-multirange",
            load("routines").excludes("app\\.(spans|address|customer)|app_reporting\\.ids_multirange"), Modes.SIGNATURES));
        cases.add(of("routines", "signatures_excludes-reporting-ids-over-and-mixed-reported-multi", load("routines").excludes("app_reporting\\.(ids|over)|app\\.(mixed|reported_multi)"),
            Modes.SIGNATURES));
        for (String fixture : allFixtures()) {
            cases.add(new Case(fixture, "schema-dump-defaults", LoadOptions.builder().schemas(schemas(fixture)).build(), RenderOptions.defaults(), null));
        }
        cases.add(new Case("sequences", "connection-schema-app-reporting", LoadOptions.builder().kinds(JOOQ_KINDS).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build(),
            Modes.SIGNATURES.render(), "app_reporting"));
        return cases;
    }

    private List<String> allFixtures()
    {
        return Stream.concat(fixtures().stream(), Stream.of("overloads")).toList();
    }

    private static Case of(String fixture, String optionsId, LoadOptions.Builder load, Modes modes)
    {
        return new Case(fixture, optionsId, load.build(), modes.render(), null);
    }

    /** The fixture's schemas, with the load options of jooq-schema-snapshot, which load an object whose definition the user may not read as a signature. */
    private static LoadOptions.Builder load(String fixture) throws IOException
    {
        return LoadOptions.builder().schemas(schemas(fixture)).kinds(JOOQ_KINDS).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES);
    }

    /** The render options that jooq-schema-snapshot sets besides the code modes and annotations: the canonical order, and none of the newer statements. */
    static RenderOptions.Builder jooqProfile()
    {
        return RenderOptions.builder().order(RenderOrder.CANONICAL).fullAggregates(false).viewOptions(false).sequenceOptions(false).typedTables(false).notNullConstraints(false)
            .foreignServerOptions(false).extensionVersions(false);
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

    @Test
    void theDependencyObjectsAreLoadedOrLeftOut() throws Exception
    {
        LoadOptions.Builder load = LoadOptions.builder().schemas(schemas("routines")).excludes("app\\.(over|over_rows|customers|span|reported|customer_view|state)");
        try (Connection connection = connection("routines")) {
            SchemaModel loaded = SchemaLoader.load(connection, load.dependencies(DependencyLoadMode.LOAD).build());
            SchemaModel ignored = SchemaLoader.load(connection, load.dependencies(DependencyLoadMode.IGNORE).build());

            assertThat(loaded.objects()).anyMatch(DatabaseObject::dependency);
            assertThat(ignored.objects()).noneMatch(DatabaseObject::dependency);
            assertThat(ignored.objects()).hasSize((int) loaded.objects().stream().filter(object -> !object.dependency()).count());
            assertThatThrownBy(() -> SchemaRenderer.render(ignored, Modes.SIGNATURES.render()))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessageContaining("which the model does not hold. Load the model with the dependency mode load, or render it with the dependency mode skip");
            RenderOptions skip = jooqProfile().views(CodeMode.SIGNATURES).routines(CodeMode.SIGNATURES).annotations(true).columnAnnotations(true)
                .dependencies(DependencyRenderMode.SKIP).build();
            assertThat(SchemaRenderer.render(ignored, skip)).isEqualTo(SchemaRenderer.render(loaded, skip));
        }
    }

    @Test
    void theKindsSelectWhatTheLoaderReads() throws Exception
    {
        try (Connection connection = connection("routines")) {
            SchemaModel tables = SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("routines")).kinds(ObjectKind.TABLE).build());
            SchemaModel routines = SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("routines")).kinds(ObjectKind.FUNCTION, ObjectKind.PROCEDURE).build());

            assertThat(tables.objects()).isNotEmpty().allSatisfy(object -> assertThat(object.kind() == ObjectKind.TABLE || object.dependency()).isTrue());
            assertThat(routines.objects()).isNotEmpty().filteredOn(object -> !object.dependency()).allSatisfy(object -> assertThat(object).isInstanceOf(Routine.class));
        }
    }

    /** The renderer leaves out the sequence of a serial column whose table the file does not hold, also when the kinds leave out the tables. */
    @Test
    void theSequenceOfASerialColumnGoesWithItsTable() throws Exception
    {
        try (Connection connection = connection("sequences")) {
            String all = SchemaRenderer.render(SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("sequences")).build()), Modes.FULL.render());
            String sequences = SchemaRenderer.render(SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("sequences")).kinds(ObjectKind.SEQUENCE).build()),
                Modes.FULL.render());

            assertThat(all).contains("CREATE SEQUENCE app.serials_id_seq ", "CREATE SEQUENCE app.plain ");
            assertThat(sequences).contains("CREATE SEQUENCE app.plain ").doesNotContain("CREATE SEQUENCE app.serials_id_seq ", "CREATE TABLE");
        }
    }

    /** A load of some kinds holds what a load of every kind holds of those kinds, besides the dependencies. */
    @Test
    void aLoadOfSomeKindsHoldsWhatAFullLoadHoldsOfThem() throws Exception
    {
        List<Set<ObjectKind>> kindSets = List.of(Set.of(ObjectKind.TABLE), Set.of(ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW), Set.of(ObjectKind.FUNCTION),
            Set.of(ObjectKind.PROCEDURE), Set.of(ObjectKind.TYPE, ObjectKind.DOMAIN), Set.of(ObjectKind.SEQUENCE, ObjectKind.SCHEMA), Set.of(ObjectKind.TRIGGER),
            Set.of(ObjectKind.RULE), Set.of(ObjectKind.EXTENSION), Set.of(ObjectKind.FOREIGN_SERVER), Set.of(ObjectKind.FOREIGN_DATA_WRAPPER));
        for (String fixture : List.of("routines", "types", "views", "sequences", "constraints", "columns", "triggers", "rules", "shipped-extension", "extensions")) {
            try (Connection connection = connection(fixture)) {
                SchemaModel full = SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas(fixture)).build());
                for (Set<ObjectKind> kinds : kindSets) {
                    SchemaModel some = SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas(fixture)).kinds(kinds).build());

                    assertThat(some.objects().stream().filter(object -> !object.dependency()).toList()).as(fixture + " " + kinds)
                        .containsExactlyInAnyOrderElementsOf(full.objects().stream().filter(object -> kinds.contains(object.kind()) && !object.dependency()).toList());
                }
            }
        }
        // The kinds of the objects of a table, or of a foreign table, select them without the table.
        for (Map.Entry<String, ObjectKind> loads : Map.of("triggers", ObjectKind.TRIGGER, "rules", ObjectKind.RULE, "shipped-extension", ObjectKind.EXTENSION, "columns",
            ObjectKind.FOREIGN_SERVER).entrySet()) {
            try (Connection connection = connection(loads.getKey())) {
                assertThat(SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas(loads.getKey())).kinds(loads.getValue()).build()).objects()).as(loads.toString())
                    .isNotEmpty().allSatisfy(object -> assertThat(object.kind()).isEqualTo(loads.getValue()));
            }
        }
    }

    String dump(Case each) throws SQLException
    {
        try (Connection connection = connection(each.fixture())) {
            if (each.connectionSchema() != null) {
                connection.setSchema(each.connectionSchema());
            }
            return SchemaRenderer.render(SchemaLoader.load(connection, each.load()), each.render());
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

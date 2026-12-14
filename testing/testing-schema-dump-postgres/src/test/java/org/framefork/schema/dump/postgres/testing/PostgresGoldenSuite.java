package org.framefork.schema.dump.postgres.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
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
import java.util.stream.IntStream;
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
import org.testcontainers.containers.Container;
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

    /** An empty server of the same image, into which the round trip loads the rendered files, a database per fixture. */
    private PostgreSQLContainer target;

    /** The image to test, pinned to a patch version. */
    abstract String image();

    /** The names of the fixture files, in the order they load. {@code overloads} loads last, as it takes the OIDs of the cluster up to 100000. */
    List<String> fixtures()
    {
        return List.of("columns", "constraints", "extension-names", "extensions", "foreign-key-cycle", "indexes", "inheritance-changes", "matview-index-functions", "names",
            "partition-functions", "partition-identity", "partition-row-functions", "partition-trigger-states", "partitions", "routine-comments", "routines",
            "row-type-functions", "rules", "search-path", "search-path-routines", "sequence-values", "sequences", "shipped-extension", "triggers", "types", "views");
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
            .foreignServerOptions(false).extensionVersions(false).sessionPreamble(false).separateConstraints(false).inheritedColumns(true).foreignTableOptions(false)
            .systemObjects(true);
    }

    @BeforeAll
    void startTheDatabaseWithTheFixtures() throws Exception
    {
        container = server();
        target = server();
        container.start();
        target.start();
        for (String fixture : allFixtures()) {
            load(fixture, sql(fixture));
        }
    }

    /** A server of the image with the extension {@code tiny} installed, not started. */
    private PostgreSQLContainer server() throws IOException
    {
        PostgreSQLContainer server = new PostgreSQLContainer(DockerImageName.parse(image()).asCompatibleSubstituteFor("postgres"));
        server.setWaitStrategy(Wait.forSuccessfulCommand("pg_isready --host=127.0.0.1"));
        server.withTmpFs(Map.of("/var/lib/postgresql", "rw"));
        server.withLabel("purpose", "schema-dump-golden-test");
        for (String file : List.of("tiny.control", "tiny--1.0.sql")) {
            server.withCopyToContainer(Transferable.of(resource("/extension/" + file)), "/usr/share/postgresql/" + image().replaceFirst("postgres:(\\d+).*", "$1") + "/extension/" + file);
        }
        return server;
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

    /**
     * The fixtures whose file renders differently once loaded into another database, while it means the same, each with the reason. Such a file still has
     * to apply without an error, and its render after the load has to be a fixed point: loaded once more, it renders the same.
     */
    private static final Map<String, String> RELOAD_CHANGES_THE_TEXT = Map.of(
        "views", "PostgreSQL prints the select of a view of bare VALUES as FROM (VALUES …) \"*VALUES*\", which it prints as FROM ( VALUES …) once loaded again");

    /**
     * Every fixture, with every schema of its database, rendered with the default options, loads with {@code psql} into an empty database of the same
     * image, and that database renders the same file. A second render of the fixture gives the same file too. A fixture of
     * {@link #RELOAD_CHANGES_THE_TEXT} loads, and the render of its loaded database loads into another one and renders the same.
     */
    @TestFactory
    Stream<DynamicTest> everyFixtureLoadsIntoAnEmptyDatabaseAndRendersTheSameFile()
    {
        return allFixtures().stream().map(fixture -> DynamicTest.dynamicTest(fixture, () -> {
            String rendered;
            String again;
            LoadOptions load;
            try (Connection connection = connection(fixture)) {
                load = LoadOptions.builder().schemas(userSchemas(connection)).build();
                rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
                again = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
            }
            assertThat(rendered).as("the render of " + fixture).isNotBlank();
            assertThat(again).as("a second render of " + fixture).isEqualTo(rendered);

            String reloaded = applyAndRender(fixture, rendered, load);
            List<String> sourceCatalog;
            List<String> targetCatalog;
            try (Connection source = connection(fixture); Connection loaded = targetConnection(fixture)) {
                sourceCatalog = catalog(source, load.schemas());
                targetCatalog = catalog(loaded, load.schemas());
            }
            // The comparison holds facts of every kind that the file states, so it does not pass on two empty lists.
            for (Map.Entry<String, List<String>> kind : Map.of("column ", List.of("CREATE TABLE ", "CREATE VIEW ", "CREATE MATERIALIZED VIEW "),
                "constraint ", List.of("CONSTRAINT "), "index ", List.of("CREATE INDEX ", "CREATE UNIQUE INDEX ", "PRIMARY KEY", "UNIQUE")).entrySet()) {
                if (kind.getValue().stream().anyMatch(rendered::contains)) {
                    assertThat(sourceCatalog).as("the " + kind.getKey() + "facts of " + fixture).anyMatch(line -> line.startsWith(kind.getKey()));
                }
            }
            assertThat(targetCatalog).as("the catalog of the loaded " + fixture).isEqualTo(sourceCatalog);
            assertThat(reloaded).as("the render of the loaded " + fixture).isNotBlank();
            if (RELOAD_CHANGES_THE_TEXT.containsKey(fixture)) {
                // The exception stays as narrow as its reason: the file differs, and only on the lines it names.
                List<String> before = rendered.lines().toList();
                List<String> after = reloaded.lines().toList();
                assertThat(after).as("the lines of the loaded " + fixture).hasSameSizeAs(before);
                List<Integer> differing = IntStream.range(0, before.size()).filter(i -> !before.get(i).equals(after.get(i))).boxed().toList();
                assertThat(differing).as("the lines that differ in the loaded " + fixture).isNotEmpty()
                    .allSatisfy(i -> assertThat(before.get(i)).contains("VALUES"));
                assertThat(applyAndRender(fixture + "-again", reloaded, load)).as("the render of " + fixture + " loaded twice, as " + RELOAD_CHANGES_THE_TEXT.get(fixture))
                    .isEqualTo(reloaded);
            } else {
                assertThat(reloaded).as("the render of the loaded " + fixture).isEqualTo(rendered);
            }
        }));
    }

    /** Applies the file with {@code psql} to a new database of the target server, and renders that database. */
    private String applyAndRender(String database, String file, LoadOptions load) throws Exception
    {
        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + database + "\"");
        }
        String path = "/tmp/round-trip-" + database + ".sql";
        target.copyFileToContainer(Transferable.of(file), path);
        Container.ExecResult applied = target.execInContainer("psql", "--username", target.getUsername(), "--dbname", database, "--no-psqlrc", "--quiet",
            "--set", "ON_ERROR_STOP=1", "--file", path);
        assertThat(applied.getExitCode()).as("psql of " + database + ":\n" + applied.getStderr() + "\n" + applied.getStdout()).isZero();
        try (Connection connection = targetConnection(database)) {
            return SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
        }
    }

    private Connection targetConnection(String database) throws SQLException
    {
        return DriverManager.getConnection(target.getJdbcUrl().replace("/" + target.getDatabaseName() + "?", "/" + database + "?"), target.getUsername(), target.getPassword());
    }

    /**
     * What the catalog says of the schemas, beyond what a file states, one line per fact, sorted: per column its type, {@code NOT NULL}, default, identity,
     * generation and whether its table defines it itself; per constraint its definition, whether it is validated and defined locally; per index its
     * definition, whether it is valid and ready, and the index it is attached to; per trigger and rule its definition and when it fires.
     */
    private static List<String> catalog(Connection connection, List<String> schemas) throws SQLException
    {
        String sql = """
            WITH s AS (SELECT unnest(?::text[]) AS nspname)
            SELECT line FROM (
                SELECT format('column %s.%s.%s %s notnull=%s default=%s identity=%s generated=%s local=%s', n.nspname, c.relname, a.attname,
                    format_type(a.atttypid, a.atttypmod), a.attnotnull, coalesce(pg_get_expr(d.adbin, d.adrelid), ''), a.attidentity, a.attgenerated, a.attislocal) AS line
                FROM pg_attribute a
                JOIN pg_class c ON c.oid = a.attrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
                WHERE n.nspname IN (SELECT nspname FROM s) AND c.relkind IN ('r', 'p', 'f', 'v', 'm', 'c') AND a.attnum > 0 AND NOT a.attisdropped
                UNION ALL
                SELECT format('constraint %s.%s.%s %s validated=%s local=%s', n.nspname, coalesce(c.relname, t.typname), k.conname, pg_get_constraintdef(k.oid), k.convalidated,
                    k.conislocal)
                FROM pg_constraint k
                JOIN pg_namespace n ON n.oid = k.connamespace
                LEFT JOIN pg_class c ON c.oid = k.conrelid
                LEFT JOIN pg_type t ON t.oid = k.contypid
                WHERE n.nspname IN (SELECT nspname FROM s)
                UNION ALL
                SELECT format('index %s.%s %s valid=%s ready=%s parent=%s', n.nspname, x.relname, pg_get_indexdef(i.indexrelid), i.indisvalid, i.indisready, coalesce(p.relname, ''))
                FROM pg_index i
                JOIN pg_class x ON x.oid = i.indexrelid
                JOIN pg_namespace n ON n.oid = x.relnamespace
                LEFT JOIN pg_inherits h ON h.inhrelid = i.indexrelid
                LEFT JOIN pg_class p ON p.oid = h.inhparent
                WHERE n.nspname IN (SELECT nspname FROM s)
                UNION ALL
                SELECT format('trigger %s.%s.%s %s enabled=%s', n.nspname, c.relname, g.tgname, pg_get_triggerdef(g.oid), g.tgenabled)
                FROM pg_trigger g
                JOIN pg_class c ON c.oid = g.tgrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s) AND NOT g.tgisinternal
                UNION ALL
                SELECT format('rule %s.%s.%s %s enabled=%s', n.nspname, c.relname, r.rulename, pg_get_ruledef(r.oid), r.ev_enabled)
                FROM pg_rewrite r
                JOIN pg_class c ON c.oid = r.ev_class
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s) AND r.rulename <> '_RETURN'
            ) facts
            ORDER BY line COLLATE "C"
            """;
        List<String> lines = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("text", schemas.toArray()));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    lines.add(rows.getString(1));
                }
            }
        }
        return lines;
    }

    /** The schemas of the connection's database, without those of PostgreSQL itself. */
    private static List<String> userSchemas(Connection connection) throws SQLException
    {
        List<String> schemas = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT nspname FROM pg_namespace WHERE nspname !~ '^pg_' AND nspname <> 'information_schema' ORDER BY nspname")) {
            while (rows.next()) {
                schemas.add(rows.getString(1));
            }
        }
        return schemas;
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

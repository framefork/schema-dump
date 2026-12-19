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
import java.util.LinkedHashMap;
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
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.SchemaLoader;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.SchemaRenderer;
import org.framefork.schema.dump.Trigger;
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

    /** The schemas of a fixture whose file does not say otherwise, of which it loads the ones the file creates. */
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
            "owners-and-grants", "partition-functions", "partition-identity", "partition-row-functions", "partition-trigger-states", "partitions", "routine-comments",
            "routines", "row-type-functions", "rules", "search-path", "search-path-routines", "sequence-values", "sequences", "shipped-extension", "triggers", "types",
            "views");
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
        cases.add(of("sequences", "signatures_excludes-lender-vlender", load("sequences").excludes("app\\.(lender|vlender)"), Modes.SIGNATURES));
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
        cases.add(new Case("owners-and-grants", "schema-dump-access", LoadOptions.builder().schemas(schemas("owners-and-grants")).build(), WITH_ACCESS, null));
        // The driver sets the schema as SET search_path TO '<schema>', so the empty one is the session of SET search_path = ''.
        cases.add(new Case("sequences", "schema-dump-defaults_empty-search-path", LoadOptions.builder().schemas(schemas("sequences")).build(), RenderOptions.defaults(), ""));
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
            .systemObjects(true).owners(false).grants(false).rowLevelSecurity(false).sequenceValues(false)
            .storedSqlModes(false).databaseStatements(false);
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
        // The roles that the fixtures created, which a file with owners and privileges needs where it loads; a file creates no roles.
        List<String> roles = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(), container.getPassword());
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT format('CREATE ROLE %I', rolname) FROM pg_roles WHERE rolname !~ '^pg_' AND rolname <> current_user ORDER BY 1")) {
            while (rows.next()) {
                roles.add(rows.getString(1));
            }
        }
        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            for (String role : roles) {
                statement.execute(role);
            }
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

    /** The default render options with the owners, privileges, row-level security and sequence values. */
    private static final RenderOptions WITH_ACCESS = RenderOptions.builder().owners(true).grants(true).rowLevelSecurity(true).sequenceValues(true).build();

    /**
     * Every fixture, with every schema of its database, rendered with the default options, loads with {@code psql} into an empty database of the same
     * image, and that database renders the same file and has the same catalog. A second render of the fixture gives the same file too. A fixture of
     * {@link #RELOAD_CHANGES_THE_TEXT} loads, and the render of its loaded database loads into another one and renders the same.
     */
    @TestFactory
    Stream<DynamicTest> everyFixtureLoadsIntoAnEmptyDatabaseAndRendersTheSameFile()
    {
        return allFixtures().stream().map(fixture -> DynamicTest.dynamicTest(fixture, () -> roundTrip(fixture, RenderOptions.defaults(), false, "")));
    }

    /**
     * As {@link #everyFixtureLoadsIntoAnEmptyDatabaseAndRendersTheSameFile()}, with the owners, privileges, row-level security and sequence values, into
     * databases of a server that has the source's roles, and with them in the catalog too.
     */
    @TestFactory
    Stream<DynamicTest> everyFixtureLoadsWithItsOwnersPrivilegesSecurityAndSequenceValues()
    {
        return allFixtures().stream().map(fixture -> DynamicTest.dynamicTest(fixture, () -> roundTrip(fixture, WITH_ACCESS, true, "-access")));
    }

    /**
     * A role without {@code USAGE} on the schema, which cannot read the sequences, loads the owners, privileges and policies, and a file without the values
     * of the sequences.
     */
    @Test
    void aRoleThatCannotReadTheSequencesLoadsWithoutTheirValues() throws Exception
    {
        try (Connection connection = connection("owners-and-grants"); Statement statement = connection.createStatement()) {
            statement.execute("CREATE ROLE schema_dump_nobody LOGIN PASSWORD 'nobody'");
        }
        String rendered;
        try (Connection connection = DriverManager.getConnection(url("owners-and-grants"), "schema_dump_nobody", "nobody")) {
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, LoadOptions.builder().schemas(List.of("app")).build()), WITH_ACCESS);
        }
        assertThat(rendered).contains("ALTER TABLE app.account OWNER TO schema_dump_owner", "GRANT SELECT ON TABLE app.account TO schema_dump_reader",
            "CREATE POLICY own_rows ON app.account").doesNotContain("setval");
    }

    private void roundTrip(String fixture, RenderOptions options, boolean access, String suffix) throws Exception
    {
        String rendered;
        String again;
        LoadOptions load;
        try (Connection connection = connection(fixture)) {
            load = LoadOptions.builder().schemas(userSchemas(connection)).build();
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), options);
            again = SchemaRenderer.render(SchemaLoader.load(connection, load), options);
        }
        assertThat(rendered).as("the render of " + fixture).isNotBlank();
        assertThat(again).as("a second render of " + fixture).isEqualTo(rendered);

        String reloaded = applyAndRender(fixture + suffix, rendered, load, options);
        List<String> sourceCatalog;
        List<String> targetCatalog;
        try (Connection source = connection(fixture); Connection loaded = targetConnection(fixture + suffix)) {
            sourceCatalog = catalog(source, load.schemas(), access);
            targetCatalog = catalog(loaded, load.schemas(), access);
        }
        // The comparison holds facts of every kind that the file states, so it does not pass on two empty lists.
        for (Map.Entry<String, List<String>> kind : Map.of("column ", List.of("CREATE TABLE ", "CREATE VIEW ", "CREATE MATERIALIZED VIEW "),
            "constraint ", List.of("CONSTRAINT "), "index ", List.of("CREATE INDEX ", "CREATE UNIQUE INDEX ", "PRIMARY KEY", "UNIQUE"), "policy ", List.of("CREATE POLICY "),
            "acl ", List.of("GRANT ", "REVOKE "), "owner ", List.of(" OWNER TO ")).entrySet()) {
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
            assertThat(applyAndRender(fixture + suffix + "-again", reloaded, load, options)).as("the render of " + fixture + " loaded twice, as "
                + RELOAD_CHANGES_THE_TEXT.get(fixture)).isEqualTo(reloaded);
        } else {
            assertThat(reloaded).as("the render of the loaded " + fixture).isEqualTo(rendered);
        }
    }

    /** Applies the file with {@code psql} to a new database of the target server, and renders that database. */
    private String applyAndRender(String database, String file, LoadOptions load, RenderOptions options) throws Exception
    {
        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + database + "\"");
        }
        apply(database, "round-trip-" + database, file);
        try (Connection connection = targetConnection(database)) {
            return SchemaRenderer.render(SchemaLoader.load(connection, load), options);
        }
    }

    /** Applies the file with {@code psql} to the database of the target server, and fails on its first error. */
    private void apply(String database, String name, String file) throws Exception
    {
        String path = "/tmp/" + name + ".sql";
        target.copyFileToContainer(Transferable.of(file), path);
        Container.ExecResult applied = target.execInContainer("psql", "--username", target.getUsername(), "--dbname", database, "--no-psqlrc", "--quiet",
            "--set", "ON_ERROR_STOP=1", "--file", path);
        assertThat(applied.getExitCode()).as("psql of " + name + ":\n" + applied.getStderr() + "\n" + applied.getStdout()).isZero();
    }

    /**
     * A fixture's model renders as two files, the first without the triggers and rules and the second with only them, which load in that order into an
     * empty database: it has the catalog of the source, and renders as the source does in one file.
     */
    @TestFactory
    Stream<DynamicTest> theTriggersAndRulesLoadFromAFileOfTheirOwnAfterTheRest()
    {
        return Stream.of("triggers", "rules", "partition-trigger-states").map(fixture -> DynamicTest.dynamicTest(fixture, () -> {
            String database = fixture + "-two-files";
            LoadOptions load;
            SchemaModel model;
            List<String> sourceCatalog;
            try (Connection connection = connection(fixture)) {
                load = LoadOptions.builder().schemas(userSchemas(connection)).build();
                model = SchemaLoader.load(connection, load);
                sourceCatalog = catalog(connection, load.schemas(), false);
            }
            List<DatabaseObject> triggers = model.objects().stream().filter(object -> object instanceof Trigger || object instanceof Rule).toList();
            assertThat(triggers).as("the triggers and rules of " + fixture).isNotEmpty();
            String rest = SchemaRenderer.render(new SchemaModel(model.dialect(), model.schemas(), model.objects().stream().filter(object -> !triggers.contains(object)).toList(),
                model.searchPath()), RenderOptions.defaults());
            String onlyTriggers = SchemaRenderer.render(new SchemaModel(model.dialect(), model.schemas(), triggers, model.searchPath()), RenderOptions.defaults());
            assertThat(onlyTriggers).as("the file of the triggers and rules of " + fixture).containsAnyOf("CREATE TRIGGER ", "CREATE RULE ");

            try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE \"" + database + "\"");
            }
            apply(database, database + "-rest", rest);
            apply(database, database + "-triggers", onlyTriggers);
            try (Connection connection = targetConnection(database)) {
                assertThat(catalog(connection, load.schemas(), false)).as("the catalog of " + fixture + " loaded from two files").isEqualTo(sourceCatalog);
                assertThat(SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults())).as("the render of " + fixture + " loaded from two files")
                    .isEqualTo(SchemaRenderer.render(model, RenderOptions.defaults()));
            }
        }));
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
    private static List<String> catalog(Connection connection, List<String> schemas, boolean access) throws SQLException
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
                -- access facts
            ) facts
            ORDER BY line COLLATE "C"
            """;
        String accessSql = !access ? "" : """
                UNION ALL
                SELECT format('owner %s %s.%s %s', o.kind, o.schema, o.name, r.rolname) FROM owned o JOIN pg_roles r ON r.oid = o.owner
                UNION ALL
                SELECT format('acl %s %s.%s %s', o.kind, o.schema, o.name, coalesce((SELECT string_agg(e, ',' ORDER BY e) FROM (SELECT format('%s=%s/%s%s',
                    coalesce(g.rolname, 'PUBLIC'), a.privilege_type, coalesce(t.rolname, ''), CASE WHEN a.is_grantable THEN '*' ELSE '' END) AS e FROM aclexplode(o.acl) a
                    LEFT JOIN pg_roles g ON g.oid = a.grantee LEFT JOIN pg_roles t ON t.oid = a.grantor) z), 'default'))
                FROM owned o
                UNION ALL
                SELECT format('policy %s.%s.%s permissive=%s command=%s roles=%s using=%s check=%s', n.nspname, c.relname, p.polname, p.polpermissive, p.polcmd,
                    (SELECT string_agg(e, ',' ORDER BY e) FROM (SELECT CASE WHEN x = 0 THEN 'PUBLIC' ELSE x::regrole::text END AS e FROM unnest(p.polroles) x) z),
                    coalesce(pg_get_expr(p.polqual, p.polrelid), ''), coalesce(pg_get_expr(p.polwithcheck, p.polrelid), ''))
                FROM pg_policy p
                JOIN pg_class c ON c.oid = p.polrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s)
                UNION ALL
                SELECT format('rls %s.%s enabled=%s forced=%s', n.nspname, c.relname, c.relrowsecurity, c.relforcerowsecurity)
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s) AND c.relkind IN ('r', 'p')
            """;
        sql = sql.replace("-- access facts", accessSql).replace("WITH s AS (SELECT unnest(?::text[]) AS nspname)", access ? """
            WITH s AS (SELECT unnest(?::text[]) AS nspname),
            owned AS (
                SELECT 'relation' AS kind, n.nspname AS schema, c.relname::text AS name, c.relowner AS owner, c.relacl AS acl
                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s) AND c.relkind IN ('r', 'p', 'f', 'v', 'm', 'S')
                UNION ALL
                SELECT 'column', n.nspname, c.relname || '.' || a.attname, c.relowner, a.attacl
                FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (SELECT nspname FROM s) AND a.attnum > 0 AND NOT a.attisdropped AND c.relkind IN ('r', 'p', 'f', 'v', 'm')
                UNION ALL
                SELECT 'type', n.nspname, t.typname::text, t.typowner, t.typacl
                FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace LEFT JOIN pg_class r ON r.oid = t.typrelid
                WHERE n.nspname IN (SELECT nspname FROM s) AND (t.typtype IN ('e', 'r', 'd') OR (t.typtype = 'c' AND r.relkind = 'c'))
                UNION ALL
                SELECT 'routine', n.nspname, p.oid::regprocedure::text, p.proowner, p.proacl
                FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                WHERE n.nspname IN (SELECT nspname FROM s)
                UNION ALL
                SELECT 'schema', n.nspname, n.nspname::text, n.nspowner, n.nspacl
                FROM pg_namespace n
                WHERE n.nspname IN (SELECT nspname FROM s)
            )""" : "WITH s AS (SELECT unnest(?::text[]) AS nspname)");
        List<String> lines = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("text", schemas.toArray()));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    lines.add(rows.getString(1));
                }
            }
        }
        if (access) {
            lines.addAll(sequenceValues(connection, schemas));
            lines.sort(null);
        }
        return lines;
    }

    /** The last value of every sequence of the schemas, and whether it was given. */
    private static List<String> sequenceValues(Connection connection, List<String> schemas) throws SQLException
    {
        List<String> sequences = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT format('%I.%I', n.nspname, c.relname) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.relkind = 'S' AND n.nspname = ANY (?)")) {
            statement.setArray(1, connection.createArrayOf("text", schemas.toArray()));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    sequences.add(rows.getString(1));
                }
            }
        }
        List<String> result = new ArrayList<>();
        for (String sequence : sequences) {
            try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("SELECT last_value, is_called FROM " + sequence)) {
                rows.next();
                result.add("sequence " + sequence + " last_value=" + rows.getLong(1) + " called=" + rows.getBoolean(2));
            }
        }
        return result;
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

    /**
     * The serial sequence of a table that the file leaves out is in the file when another table or a view borrows it in a default, without its
     * ownership, so the file loads into an empty database; with both tables, the file holds it once, with its ownership.
     */
    @Test
    void aSerialSequenceThatAnotherTableBorrowsLoadsWithoutItsTable() throws Exception
    {
        String withoutLender;
        String withBoth;
        try (Connection connection = connection("sequences")) {
            withoutLender = SchemaRenderer.render(SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("sequences")).excludes("app\\.(lender|vlender)").build()),
                RenderOptions.defaults());
            withBoth = SchemaRenderer.render(SchemaLoader.load(connection, LoadOptions.builder().schemas(schemas("sequences")).build()), RenderOptions.defaults());
        }
        assertThat(withoutLender).containsOnlyOnce("CREATE SEQUENCE app.lender_id_seq ").containsOnlyOnce("CREATE SEQUENCE app.vlender_id_seq ")
            .contains("CREATE TABLE app.borrower ", "CREATE VIEW app.vborrower ")
            .doesNotContain("CREATE TABLE app.lender ", "OWNED BY app.lender.", "CREATE TABLE app.vlender ", "OWNED BY app.vlender.");
        assertThat(withBoth).containsOnlyOnce("CREATE SEQUENCE app.lender_id_seq ").contains("ALTER SEQUENCE app.lender_id_seq OWNED BY app.lender.id");

        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"sequences-without-lender\"");
        }
        apply("sequences-without-lender", "sequences-without-lender", withoutLender);
        try (Connection connection = targetConnection("sequences-without-lender"); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("INSERT INTO app.borrower DEFAULT VALUES RETURNING id")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(1);
        }
        try (Connection connection = targetConnection("sequences-without-lender"); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("INSERT INTO app.vborrower DEFAULT VALUES RETURNING x")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(1);
        }
    }

    /**
     * A session that ran {@code SET search_path = ''}, which PostgreSQL then prints as {@code ""}, gives a file that starts with
     * {@code SET search_path = ''}, loads with {@code psql} into an empty database, and renders the same from there in such a session.
     */
    @Test
    void aFileOfASessionWithAnEmptySearchPathLoads() throws Exception
    {
        LoadOptions load = LoadOptions.builder().schemas(schemas("sequences")).build();
        String rendered;
        try (Connection connection = connection("sequences")) {
            assertThat(emptySearchPath(connection)).isEqualTo("\"\"");
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
        }
        assertThat(rendered).contains("\nSET search_path = '';\n").doesNotContain("SET search_path = \"\"");
        assertThat(rendered).isEqualTo(dump(cases().stream().filter(each -> each.optionsId().equals("schema-dump-defaults_empty-search-path")).findFirst().orElseThrow()));

        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"sequences-empty-search-path\"");
        }
        apply("sequences-empty-search-path", "sequences-empty-search-path", rendered);
        try (Connection connection = targetConnection("sequences-empty-search-path")) {
            emptySearchPath(connection);
            assertThat(SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults())).isEqualTo(rendered);
        }
    }

    /**
     * A session that ran {@code SET search_path = '', public}, which PostgreSQL then prints as {@code "", public}, gives a file that starts with
     * {@code SET search_path = '', public}, which {@code psql} takes and which sets the same {@code search_path}, and the file loads into an empty database.
     */
    @Test
    void aFileOfASessionWithAnEmptyElementInItsSearchPathLoads() throws Exception
    {
        LoadOptions load = LoadOptions.builder().schemas(schemas("sequences")).build();
        String rendered;
        try (Connection connection = connection("sequences")) {
            assertThat(searchPath(connection, "'', public")).isEqualTo("\"\", public");
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
        }
        assertThat(rendered).contains("\nSET search_path = '', public;\n");

        assertThat(searchPathAfterPsql("sequences-empty-search-path-element", rendered)).isEqualTo("\"\", public");
        try (Connection connection = targetConnection("sequences-empty-search-path-element")) {
            searchPath(connection, "'', public");
            assertThat(SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults())).isEqualTo(rendered);
        }
    }

    /**
     * A {@code search_path} that the session got other than through {@code SET}, which PostgreSQL prints as it was given, gives a file whose {@code SET}
     * names each schema as {@code quote_ident} does, which psql takes, which sets the same schemas, and which cannot run a statement of its own: from the
     * connection parameter {@code currentSchema}, from {@code set_config} with {@code $user} bare or with a {@code ;} in a name, and every keyword.
     */
    @Test
    void aFileOfASessionWithASearchPathFromOutsideSetLoads() throws Exception
    {
        LoadOptions load = LoadOptions.builder().schemas(schemas("sequences")).build();
        String rendered;
        try (Connection connection = DriverManager.getConnection(url("sequences") + "&currentSchema=my-app", container.getUsername(), container.getPassword());
             Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("SELECT current_setting('search_path')")) {
            rows.next();
            assertThat(rows.getString(1)).isEqualTo("my-app");
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
        }
        assertThat(rendered).contains("\nSET search_path = \"my-app\";\n");
        assertThat(searchPathAfterPsql("search-path-current-schema", rendered)).isEqualTo("\"my-app\"");

        Map<String, String> configs = new LinkedHashMap<>();
        configs.put("$user, public", "\"$user\", public");
        configs.put("app;DROP/**/TABLE/**/x", "\"app;drop/**/table/**/x\"");
        int database = 0;
        for (Map.Entry<String, String> config : configs.entrySet()) {
            try (Connection connection = connection("sequences"); PreparedStatement statement = connection.prepareStatement("SELECT set_config('search_path', ?, false)")) {
                statement.setString(1, config.getKey());
                statement.execute();
                rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
            }
            assertThat(rendered).as(config.getKey()).contains("\nSET search_path = " + config.getValue() + ";\n");
            assertThat(searchPathAfterPsql("search-path-set-config-" + database++, rendered)).as(config.getKey()).isEqualTo(config.getValue());
        }

        // Every keyword as a schema name, as quote_ident of this server writes it; SET writes the search_path the same way.
        String keywords;
        try (Connection connection = connection("sequences"); Statement statement = connection.createStatement()) {
            try (ResultSet rows = statement.executeQuery("SELECT set_config('search_path', string_agg(quote_ident(word), ', ' ORDER BY word), false) FROM pg_get_keywords()")) {
                rows.next();
                keywords = rows.getString(1);
            }
            rendered = SchemaRenderer.render(SchemaLoader.load(connection, load), RenderOptions.defaults());
        }
        assertThat(rendered.lines().filter(line -> line.startsWith("SET search_path = ")).toList()).containsExactly("SET search_path = " + keywords + ";");
        assertThat(searchPathAfterPsql("search-path-keywords", rendered)).isEqualTo(keywords);
    }

    /** Applies the file with {@code psql} to a new database of the target server, and gives the {@code search_path} that the file leaves in that session. */
    private String searchPathAfterPsql(String database, String file) throws Exception
    {
        try (Connection connection = DriverManager.getConnection(target.getJdbcUrl(), target.getUsername(), target.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + database + "\"");
        }
        // The file's own SET, followed by a query of the setting it leaves, in one psql session.
        String path = "/tmp/" + database + ".sql";
        target.copyFileToContainer(Transferable.of(file + "\nSELECT current_setting('search_path');\n"), path);
        Container.ExecResult applied = target.execInContainer("psql", "--username", target.getUsername(), "--dbname", database, "--no-psqlrc", "--quiet", "--tuples-only",
            "--no-align", "--set", "ON_ERROR_STOP=1", "--file", path);
        assertThat(applied.getExitCode()).as("psql of " + database + ":\n" + applied.getStderr() + "\n" + applied.getStdout()).isZero();
        return applied.getStdout().strip();
    }

    /** Runs {@code SET search_path = ''} and gives the {@code search_path} as PostgreSQL prints it then. */
    private static String emptySearchPath(Connection connection) throws SQLException
    {
        return searchPath(connection, "''");
    }

    /** Runs {@code SET search_path = <value>} and gives the {@code search_path} as PostgreSQL prints it then. */
    private static String searchPath(Connection connection, String value) throws SQLException
    {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET search_path = " + value);
            try (ResultSet rows = statement.executeQuery("SELECT current_setting('search_path')")) {
                rows.next();
                return rows.getString(1);
            }
        }
    }

    /**
     * A schema that the options name and that {@code pg_namespace} does not have fails the load, which names every such schema. A schema without objects
     * loads empty, and so does one in which the role has no {@code USAGE}. Without schemas in the options, the loader takes the current schema, which
     * PostgreSQL picks among the ones of the {@code search_path} that exist.
     */
    @Test
    void aMissingSchemaFailsTheLoadAndAnEmptyOneLoads() throws Exception
    {
        load("missing-schemas", "CREATE SCHEMA empty_schema; CREATE SCHEMA hidden; CREATE TABLE hidden.t (id int); CREATE ROLE schema_dump_no_usage LOGIN PASSWORD 'no_usage';");
        try (Connection connection = connection("missing-schemas"); Statement statement = connection.createStatement()) {
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("aap").build()))
                .isInstanceOf(SQLException.class).hasMessage("Cannot load the schema 'aap': it does not exist, or this user cannot see it");
            assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.builder().schemas("missing_one", "empty_schema", "missing_two").build()))
                .isInstanceOf(SQLException.class)
                .hasMessage("Cannot load the schemas 'missing_one', 'missing_two': each does not exist, or this user cannot see it");
            assertThat(SchemaLoader.load(connection, LoadOptions.builder().schemas("empty_schema").build()).objects()).singleElement()
                .satisfies(object -> assertThat(object.name().name()).isEqualTo("empty_schema"));

            statement.execute("SET search_path = missing_one, empty_schema");
            SchemaModel current = SchemaLoader.load(connection, LoadOptions.builder().build());
            assertThat(current.schemas()).containsExactly("empty_schema");
        }
        try (Connection connection = DriverManager.getConnection(url("missing-schemas"), "schema_dump_no_usage", "no_usage")) {
            assertThat(SchemaLoader.load(connection, LoadOptions.builder().schemas("hidden").build()).schemas()).containsExactly("hidden");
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
        String sql = sql(fixture);
        Matcher schemas = FIXTURE_SCHEMAS.matcher(sql);
        // Of the default schemas, the ones the fixture creates: a load fails on a schema that does not exist.
        return schemas.find() ? List.of(schemas.group(1).split(", "))
            : SCHEMAS.stream().filter(schema -> Pattern.compile("^CREATE SCHEMA " + schema + "\\b", Pattern.MULTILINE).matcher(sql).find()).toList();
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

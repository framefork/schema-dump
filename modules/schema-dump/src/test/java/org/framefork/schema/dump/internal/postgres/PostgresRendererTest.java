package org.framefork.schema.dump.internal.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.framefork.schema.dump.CatalogOption;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.Extension;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.SchemaRenderer;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.Trigger;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.LoadEdges;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class PostgresRendererTest
{

    private static final DataType INTEGER = new DataType("integer", name("pg_catalog", "int4"), false, null, null, null);
    private static final DataType TEXT = new DataType("text", name("pg_catalog", "text"), false, null, null, null);
    private static final DataType AMOUNT = new DataType("app.amount", name("app", "amount"), false, null, null, null);

    @Test
    void aForeignKeyNamesTheSchemaOfTheTableItReferences()
    {
        assertThat(PostgresRenderer.qualifyReferencedTable("FOREIGN KEY (a) REFERENCES t(id) ON DELETE CASCADE", "t", "public.t"))
            .isEqualTo("FOREIGN KEY (a) REFERENCES public.t(id) ON DELETE CASCADE");
        assertThat(PostgresRenderer.qualifyReferencedTable("FOREIGN KEY (a) REFERENCES app.\"T (x\"(id)", "app.\"T (x\"", "app.\"T (x\""))
            .isEqualTo("FOREIGN KEY (a) REFERENCES app.\"T (x\"(id)");
        assertThatThrownBy(() -> PostgresRenderer.qualifyReferencedTable("FOREIGN KEY (a) REFERENCES u(id)", "t", "public.t")).isInstanceOf(SchemaRenderException.class);
    }

    @Test
    void aViewColumnWithALineBreakInItsNameHasNoColumnAnnotation()
    {
        assertThat(PostgresRenderer.columnAnnotation("app.v", "\"a b\"", "integer")).isEqualTo("-- @column \"a b\" integer");
        assertThatThrownBy(() -> PostgresRenderer.columnAnnotation("app.v", "\"a\nb\"", "integer")).isInstanceOf(SchemaRenderException.class)
            .hasMessage("The view app.v has a column whose name or type has a line break, \"a\nb\" integer, which a column annotation cannot hold. Exclude the view, or set the view mode none");
    }

    @Test
    void theCodeOfARoutineIsWhatFollowsItsSignature()
    {
        assertThat(PostgresRenderer.code("CREATE OR REPLACE FUNCTION f(a text DEFAULT 'x)\n RETURNS int\n LANGUAGE y')\n RETURNS text\n LANGUAGE sql\nAS $function$x$function$\n",
            "a text DEFAULT 'x)\n RETURNS int\n LANGUAGE y'", "text", null)).isEqualTo(" LANGUAGE sql\nAS $function$x$function$");
        assertThat(PostgresRenderer.code("CREATE OR REPLACE PROCEDURE f()\n LANGUAGE sql\nBEGIN ATOMIC\n SELECT '/*$body$*/';\nEND\n", "", null, "BEGIN ATOMIC\n SELECT '/*$body$*/';\nEND"))
            .isEqualTo(" LANGUAGE sql\n/*$body1$*/\nBEGIN ATOMIC\n SELECT '/*$body$*/';\nEND\n/*$body1$*/");
        assertThatThrownBy(() -> PostgresRenderer.code("CREATE OR REPLACE PROCEDURE f()\n LANGUAGE sql\n", "a int", null, null)).isInstanceOf(SchemaRenderException.class);
    }

    @Test
    void aLiteralEscapesOnlyWhenItHasACarriageReturn()
    {
        assertThat(PostgresRenderer.literal("")).isEqualTo("''");
        assertThat(PostgresRenderer.literal("it's")).isEqualTo("'it''s'");
        assertThat(PostgresRenderer.literal("C:\\path")).isEqualTo("'C:\\path'");
        assertThat(PostgresRenderer.literal("two\nlines")).isEqualTo("'two\nlines'");
        assertThat(PostgresRenderer.literal("two\r\nlines, C:\\r and it's")).isEqualTo("E'two\\r\nlines, C:\\\\r and it''s'").doesNotContain("\r");
    }

    @Test
    void anArrayOfAUserTypeWithAnUnusualArrayTypeNameGetsAnAnnotation()
    {
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("app.odd[]", name("app", "_odd_1"), false, name("app", "odd"), null, null))).isEqualTo("-- @array-type app.odd _odd_1");
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("app.odd[]", name("app", "_odd"), false, name("app", "odd"), null, null))).isNull();
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("integer[]", name("pg_catalog", "_int4"), false, name("pg_catalog", "int4"), null, null))).isNull();
        assertThat(PostgresRenderer.arrayTypeAnnotation(INTEGER)).isNull();
    }

    /** Without views, a selected view whose rows a rendered function returns has only its columns, as a dependency. */
    @Test
    void aViewThatOnlyAFunctionNeedsIsADependencyWithoutViews()
    {
        View view = new View(name("app", "totals"), false, List.of(column("total", AMOUNT, "the total")), "SELECT 1 AS total", List.of(), "the totals", false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), List.of(), Reference.Reason.COLUMN_TYPE)), null, null, List.of(), null, null);
        Routine function = new Routine(name("app", "totals_of"), Routine.Type.FUNCTION, List.of(), new DataType("app.totals", name("app", "totals"), false, null, null, null), true,
            view.name(), null, 1, null, null, null, null, null, null, false, List.of(new Reference(ObjectKind.VIEW, view.name(), List.of(), Reference.Reason.ROW_TYPE)), null, null, null, null);
        Domain amount = new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", false, List.of(), null);
        Domain unused = new Domain(name("other", "unused"), INTEGER, null, false, List.of(), null, null, true, List.of(), null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app"), amount, unused, function, view), null);

        String withoutViews = SchemaRenderer.render(model, builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).annotations(true).columnAnnotations(true).build());

        assertThat(withoutViews).isEqualTo("""
            CREATE SCHEMA IF NOT EXISTS app;

            CREATE DOMAIN app.amount AS integer;
            COMMENT ON DOMAIN app.amount IS 'an amount';

            -- @column total app.amount
            -- @not-generated
            CREATE VIEW app.totals AS
            /* body not dumped */
            SELECT
              NULL::app.amount AS total
            WHERE false;

            CREATE FUNCTION app.totals_of() RETURNS SETOF app.totals LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;
            """);
        assertThat(SchemaRenderer.render(model, builder().views(CodeMode.NONE).routines(CodeMode.NONE).build()))
            .isEqualTo("CREATE SCHEMA IF NOT EXISTS app;\n\nCREATE DOMAIN app.amount AS integer;\nCOMMENT ON DOMAIN app.amount IS 'an amount';\n");
        assertThat(SchemaRenderer.render(model, builder().routines(CodeMode.NONE).build())).contains("""
            CREATE VIEW app.totals AS
            SELECT 1 AS total;
            COMMENT ON VIEW app.totals IS 'the totals';
            COMMENT ON COLUMN app.totals.total IS 'the total';
            """).doesNotContain("@column");
    }

    /** A sequence that a serial column names goes with the column's table. */
    @Test
    void theSequenceOfASerialColumnIsLeftOutWithItsTable()
    {
        Sequence sequence = new Sequence(name("app", "t_id_seq"), INTEGER, 1, 1, 1, 2147483647, false, List.of(name("app", "t")), null, false, List.of(), 1, null, null, null, false);
        Table table = new Table(name("app", "t"), Table.Type.ORDINARY, false, false, null, null, null,
            List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true, "nextval('t_id_seq'::regclass)", null, null, null, true, null,
                false, false, null, false)),
            List.of(), List.of(), List.of(), null, false, List.of(), null, null, List.of(), null, List.of(), null, false, false, List.of());

        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(sequence, table), null), defaults()))
            .contains("CREATE SEQUENCE app.t_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(sequence), null), defaults())).isEmpty();
    }

    @Test
    void aRoutineWithoutItsBodyGetsAPlaceholderThatItsLanguageTakes()
    {
        Routine scalar = new Routine(name("app", "f"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(new Identifier("a", "a"), Routine.Mode.IN, TEXT, "'x'::text")),
            INTEGER, false, null, 2, 1, null, "CREATE OR REPLACE FUNCTION app.f(a text DEFAULT 'x'::text)\n RETURNS integer\n LANGUAGE sql\nAS $function$SELECT 1$function$\n",
            "a text DEFAULT 'x'::text", "integer", null, null, false, List.of(), null, null, null, null);
        DataType any = new DataType("\"any\"", name("pg_catalog", "any"), true, null, null, null);
        Routine internal = new Routine(name("app", "g"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(null, Routine.Mode.IN, any, null)), INTEGER, false, null, null, 2,
            null, null, null, null, null, null, false, List.of(), null, null, null, null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(scalar, internal), null);

        assertThat(SchemaRenderer.render(model, builder().routines(CodeMode.SIGNATURES).annotations(true).build())).isEqualTo("""
            -- @overload 2
            CREATE FUNCTION app.f(a text DEFAULT 'x'::text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

            CREATE FUNCTION app.g("any") RETURNS integer LANGUAGE internal AS $$any_in$$;
            """);
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(scalar), null), builder().annotations(true).build())).isEqualTo("""
            -- @overload 2
            CREATE FUNCTION app.f(a text DEFAULT 'x'::text) RETURNS integer
             LANGUAGE sql
            AS $function$SELECT 1$function$;
            """);
    }

    @Test
    void ofSeveralFunctionsOfANameThatReturnSetsTheFirstByItsArgumentsIsTheTable()
    {
        Routine first = setReturning(TEXT, 5);
        Routine second = setReturning(INTEGER, 3);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(first, second), null);

        assertThat(SchemaRenderer.render(model, builder().routines(CodeMode.SIGNATURES).annotations(true).build())).isEqualTo("""
            -- @table
            CREATE FUNCTION app.rows(a integer) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

            CREATE FUNCTION app.rows(a text) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;
            """);
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(first), null), builder().routines(CodeMode.SIGNATURES).annotations(true).build()))
            .doesNotContain("@table");
    }

    @Test
    void withoutAnnotationsOnlyTheColumnAnnotationsStay()
    {
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(setReturning(TEXT, 5), setReturning(INTEGER, 3), totalsView(), totalsOf(), amount()), null);

        String rendered = SchemaRenderer.render(model, builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).columnAnnotations(true).build());

        assertThat(rendered).doesNotContain("@table", "@not-generated").contains("-- @column total app.amount\nCREATE VIEW app.totals AS");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(setReturning(TEXT, 5), setReturning(INTEGER, 3)), null),
            builder().routines(CodeMode.SIGNATURES).build())).doesNotContain("--");
    }

    @Test
    void theDependencyModeDecidesWhetherTheFileHoldsTheObjectsThatTheRenderedOnesNeed()
    {
        Domain unselected = new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", true, List.of(), null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(totalsView(), totalsOf(), unselected), null);
        RenderOptions.Builder withoutViews = builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).annotations(true);

        assertThat(SchemaRenderer.render(model, withoutViews.dependencies(DependencyRenderMode.RENDER).build())).contains("CREATE DOMAIN app.amount AS integer;", "CREATE VIEW app.totals");
        assertThat(SchemaRenderer.render(model, withoutViews.dependencies(DependencyRenderMode.SKIP).build()))
            .isEqualTo("CREATE FUNCTION app.totals_of() RETURNS SETOF app.totals LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;\n");
        assertThatThrownBy(() -> SchemaRenderer.render(model, withoutViews.dependencies(DependencyRenderMode.FAIL).build()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The rendered objects need objects that the file holds only as dependencies, which the dependency mode fail refuses: the domain app.amount, which"
                + " the view app.totals needs; the view app.totals, which the function app.totals_of() needs. Select them with the load options, or use the dependency"
                + " mode render or skip")
            .asInstanceOf(InstanceOfAssertFactories.throwable(SchemaRenderException.class))
            .extracting(SchemaRenderException::missingDependencies, InstanceOfAssertFactories.list(SchemaRenderException.MissingDependency.class))
            .containsExactly(
                new SchemaRenderException.MissingDependency(totalsOf(), totalsOf().dependsOn().getFirst()),
                new SchemaRenderException.MissingDependency(totalsView(), totalsView().dependsOn().getFirst()));
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(amount(), totalsView()), null), builder()
            .dependencies(DependencyRenderMode.FAIL).build())).contains("CREATE VIEW app.totals");
    }

    private static Domain amount()
    {
        return new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", false, List.of(), null);
    }

    private static View totalsView()
    {
        return new View(name("app", "totals"), false, List.of(column("total", AMOUNT, "the total")), "SELECT 1 AS total", List.of(), "the totals", false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), List.of(), Reference.Reason.COLUMN_TYPE)), null, null, List.of(), null, null);
    }

    private static Routine totalsOf()
    {
        return new Routine(name("app", "totals_of"), Routine.Type.FUNCTION, List.of(), new DataType("app.totals", name("app", "totals"), false, null, null, null), true,
            name("app", "totals"), null, 1, null, null, null, null, null, null, false, List.of(new Reference(ObjectKind.VIEW, name("app", "totals"), List.of(), Reference.Reason.ROW_TYPE)),
            null, null, null, null);
    }

    @Test
    void aReferenceToAnObjectThatTheModelDoesNotHoldFailsNamingBoth()
    {
        View view = new View(name("app", "v"), false, List.of(column("a", AMOUNT, null)), "SELECT 1", List.of(), null, false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), List.of(), Reference.Reason.COLUMN_TYPE)), null, null, List.of(), null, null);

        assertThatThrownBy(() -> SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view), null), defaults()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The view app.v depends on the domain app.amount, which the model does not hold. Load the model with the dependency mode load, or render it with"
                + " the dependency mode skip")
            .asInstanceOf(InstanceOfAssertFactories.throwable(SchemaRenderException.class))
            .extracting(SchemaRenderException::missingDependencies, InstanceOfAssertFactories.list(SchemaRenderException.MissingDependency.class))
            .containsExactly(new SchemaRenderException.MissingDependency(view, view.dependsOn().getFirst()));
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view), null), builder().dependencies(DependencyRenderMode.SKIP).build()))
            .isEqualTo("CREATE VIEW app.v AS\nSELECT 1;\n");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view), null), builder().views(CodeMode.NONE).build())).isEmpty();
    }

    @Test
    void theLoadOrderPutsADomainAfterItsBaseDomainWhileTheCanonicalOrderGoesByName()
    {
        DataType base = new DataType("app.z_base", name("app", "z_base"), false, null, null, null);
        Domain zBase = new Domain(name("app", "z_base"), INTEGER, null, false, List.of(), null, null, false, List.of(), null);
        Domain aDerived = new Domain(name("app", "a_derived"), base, null, false, List.of(), null, null, false,
            List.of(new Reference(ObjectKind.DOMAIN, zBase.name(), List.of(), Reference.Reason.BASE_TYPE)), null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app"), aDerived, zBase), null);

        assertThat(SchemaRenderer.render(model, defaults()))
            .isEqualTo("CREATE SCHEMA IF NOT EXISTS app;\n\nCREATE DOMAIN app.z_base AS integer;\n\nCREATE DOMAIN app.a_derived AS app.z_base;\n");
        assertThat(SchemaRenderer.render(model, builder().order(RenderOrder.CANONICAL).build()))
            .isEqualTo("CREATE SCHEMA IF NOT EXISTS app;\n\nCREATE DOMAIN app.a_derived AS app.z_base;\n\nCREATE DOMAIN app.z_base AS integer;\n");
    }

    @Test
    void aReferenceToARoutineNamesOneOverload()
    {
        Routine ofText = setReturning(TEXT, 2);
        Routine ofInteger = setReturning(INTEGER, 1);
        Routine caller = new Routine(name("app", "a"), Routine.Type.FUNCTION, List.of(), INTEGER, false, null, null, 3, null, null, null, null, null, null, false,
            List.of(Reference.to(ofInteger, Reference.Reason.ROUTINE_USAGE)), null, null, null, null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(ofText, caller, ofInteger), null);

        LoadEdges.Key key = LoadEdges.Key.of(Dialect.POSTGRESQL, Reference.to(ofInteger, Reference.Reason.ROUTINE_USAGE));
        assertThat(key).isEqualTo(LoadEdges.Key.of(Dialect.POSTGRESQL, ofInteger)).isNotEqualTo(LoadEdges.Key.of(Dialect.POSTGRESQL, ofText));
        assertThat(SchemaRenderer.render(model, builder().routines(CodeMode.SIGNATURES).build()).lines().filter(line -> !line.isEmpty())
            .map(line -> line.substring(0, line.indexOf(')') + 1)))
            .containsExactly("CREATE FUNCTION app.rows(a integer)", "CREATE FUNCTION app.a()", "CREATE FUNCTION app.rows(a text)");
        assertThat(SchemaRenderer.render(model, builder().routines(CodeMode.SIGNATURES).order(RenderOrder.CANONICAL).build()).lines()
            .filter(line -> !line.isEmpty()).map(line -> line.substring(0, line.indexOf(')') + 1)))
            .containsExactly("CREATE FUNCTION app.a()", "CREATE FUNCTION app.rows(a integer)", "CREATE FUNCTION app.rows(a text)");
    }

    /** Foreign keys and the ownership of a sequence do not order the statements of their objects, so their cycles load. */
    @Test
    void tablesThatReferenceEachOtherAndASequenceOwnedByItsTableRenderInTheLoadOrder()
    {
        Table first = table("first", List.of(), List.of(new Reference(ObjectKind.TABLE, name("app", "second"), List.of(), Reference.Reason.FOREIGN_KEY)));
        Table second = table("second", List.of(), List.of(new Reference(ObjectKind.TABLE, name("app", "first"), List.of(), Reference.Reason.FOREIGN_KEY)));
        Sequence sequence = new Sequence(name("app", "z_id_seq"), INTEGER, 1, 1, 1, 2147483647, false, List.of(name("app", "z")), null, false,
            List.of(new Reference(ObjectKind.TABLE, name("app", "z"), List.of(), Reference.Reason.OWNED_BY)), 1, null, null, null, false);
        Table owner = table("z", List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true, "nextval('app.z_id_seq'::regclass)",
            null, null, null, true, null, false, false, null, false)), List.of(new Reference(ObjectKind.SEQUENCE, sequence.name(), List.of(), Reference.Reason.RELATION_USAGE)));
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(owner, second, sequence, first), null);

        assertThat(SchemaRenderer.render(model, defaults()).lines().filter(line -> line.startsWith("CREATE")).map(line -> line.substring(0, line.indexOf(" (") < 0 ? line.length()
            : line.indexOf(" ("))))
            .containsExactly("CREATE SEQUENCE app.z_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;", "CREATE TABLE app.first", "CREATE TABLE app.second",
                "CREATE TABLE app.z");
    }

    /**
     * The sequence of a serial column goes with its table, unless another table of the file borrows it in a default: then the file holds it, without the
     * ownership by the table it leaves out.
     */
    @Test
    void aSerialSequenceThatAnotherTableBorrowsStaysWithoutItsTable()
    {
        Sequence sequence = new Sequence(name("app", "lender_id_seq"), INTEGER, 1, 1, 1, 2147483647, false, List.of(name("app", "lender")), null, false,
            List.of(new Reference(ObjectKind.TABLE, name("app", "lender"), List.of(), Reference.Reason.OWNED_BY)), 1,
            new Sequence.OwnedBy(name("app", "lender"), new Identifier("id", "id")), null, null, false);
        Table borrower = table("borrower", List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true,
            "nextval('app.lender_id_seq'::regclass)", null, null, null, true, null, false, false, null, false)),
            List.of(new Reference(ObjectKind.SEQUENCE, sequence.name(), List.of(), Reference.Reason.RELATION_USAGE)));
        Table other = table("other", List.of(), List.of());

        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(borrower, sequence), null), defaults()))
            .startsWith("CREATE SEQUENCE app.lender_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;\n\nCREATE TABLE app.borrower (")
            .doesNotContain("OWNED BY");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(other, sequence), null), defaults()))
            .doesNotContain("lender_id_seq");
    }

    @Test
    void aTriggerOrRuleFollowsItsTableWithItsStateAndComment()
    {
        Table table = table("t", List.of(), List.of());
        Trigger trigger = new Trigger(name("app", "touch"), table.name(), "CREATE TRIGGER touch BEFORE UPDATE ON app.t FOR EACH ROW EXECUTE FUNCTION app.f()",
            Trigger.FiringState.REPLICA, false, "keeps it fresh", false, List.of(), null, null, null, null);
        Rule rule = new Rule(name("app", "keep"), table.name(), "CREATE RULE keep AS\n    ON DELETE TO app.t DO INSTEAD NOTHING", Trigger.FiringState.DISABLED, null, false,
            List.of());
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(rule, trigger, table), null);

        assertThat(SchemaRenderer.render(model, defaults())).isEqualTo("""
            CREATE TABLE app.t ();

            CREATE TRIGGER touch BEFORE UPDATE ON app.t FOR EACH ROW EXECUTE FUNCTION app.f();
            ALTER TABLE app.t ENABLE REPLICA TRIGGER touch;
            COMMENT ON TRIGGER touch ON app.t IS 'keeps it fresh';

            CREATE RULE keep AS
                ON DELETE TO app.t DO INSTEAD NOTHING;
            ALTER TABLE app.t DISABLE RULE keep;
            """);
        // Without its table in the model, as in a file of only the triggers and rules that loads after the rest.
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(rule, trigger), null), defaults())).isEqualTo("""
            CREATE TRIGGER touch BEFORE UPDATE ON app.t FOR EACH ROW EXECUTE FUNCTION app.f();
            ALTER TABLE app.t ENABLE REPLICA TRIGGER touch;
            COMMENT ON TRIGGER touch ON app.t IS 'keeps it fresh';

            CREATE RULE keep AS
                ON DELETE TO app.t DO INSTEAD NOTHING;
            ALTER TABLE app.t DISABLE RULE keep;
            """);
    }

    @Test
    void anExtensionAndAForeignServerLeaveOutTheirVersionAndOptionsByDefault()
    {
        Extension extension = new Extension(name("app", "citext"), "1.6", "data type for case-insensitive character strings", false, List.of());
        ObjectName wrapperName = new ObjectName("", "dummy", "", "dummy");
        ForeignDataWrapper wrapper = new ForeignDataWrapper(wrapperName, null, null, List.of(), null, false, List.of(), null);
        ForeignServer server = new ForeignServer(new ObjectName("", "Dummy Server", "", "\"Dummy Server\""), new Identifier("dummy", "dummy"), null, "1",
            List.of(new CatalogOption("host", "db.example"), new CatalogOption("Port", "5432")), "the server", false, List.of(), null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(server, wrapper, extension, schema("app")), null);

        assertThat(SchemaRenderer.render(model, defaults())).isEqualTo("""
            CREATE SCHEMA IF NOT EXISTS app;

            CREATE EXTENSION IF NOT EXISTS citext WITH SCHEMA app;

            CREATE FOREIGN DATA WRAPPER dummy;

            CREATE SERVER "Dummy Server" VERSION '1' FOREIGN DATA WRAPPER dummy;
            COMMENT ON SERVER "Dummy Server" IS 'the server';
            """);
        assertThat(SchemaRenderer.render(model, builder().foreignServerOptions(true).extensionVersions(true).build()))
            .contains("CREATE SERVER \"Dummy Server\" VERSION '1' FOREIGN DATA WRAPPER dummy OPTIONS (host 'db.example', \"Port\" '5432');",
                "CREATE EXTENSION IF NOT EXISTS citext WITH SCHEMA app VERSION '1.6';");
    }

    @Test
    void aHypotheticalSetAggregateStatesEveryOptionUnlessTheOptionsAskForTheShortForm()
    {
        DataType any = new DataType("\"any\"", name("pg_catalog", "any"), true, null, null, null);
        DataType internal = new DataType("internal", name("pg_catalog", "internal"), true, null, null, null);
        Routine.Aggregate aggregate = new Routine.Aggregate(name("pg_catalog", "ordered_set_transition_multi"), internal, name("pg_catalog", "rank_final"), null,
            Routine.Aggregate.Kind.HYPOTHETICAL, 1, 0, true, Routine.Aggregate.Modify.READ_WRITE, null, null, null, null, null, Routine.Aggregate.Parallel.SAFE);
        Routine ranked = new Routine(name("app", "ranked"), Routine.Type.AGGREGATE, List.of(new Routine.Parameter(null, Routine.Mode.VARIADIC, any, null)),
            new DataType("bigint", name("pg_catalog", "int8"), false, null, null, null), false, null, null, 1, aggregate, null, null, null, null, null, false, List.of(), null, null, null, null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(ranked), null);

        assertThat(SchemaRenderer.render(model, defaults())).isEqualTo("CREATE AGGREGATE app.ranked(VARIADIC \"any\" ORDER BY VARIADIC \"any\")"
            + " (SFUNC = pg_catalog.ordered_set_transition_multi, STYPE = internal, FINALFUNC = pg_catalog.rank_final, FINALFUNC_EXTRA, PARALLEL = SAFE, HYPOTHETICAL);\n");
        assertThat(SchemaRenderer.render(model, builder().fullAggregates(false).build())).isEqualTo("CREATE AGGREGATE app.ranked(VARIADIC \"any\")"
            + " (SFUNC = pg_catalog.ordered_set_transition_multi, STYPE = internal, FINALFUNC = pg_catalog.rank_final);\n");
    }

    @Test
    void theOptionsOfViewsSequencesIdentityColumnsAndTypedTablesAreThereUnlessTheOptionsLeaveThemOut()
    {
        View view = new View(name("app", "v"), false, List.of(column("a", INTEGER, null)), "SELECT 1 AS a", List.of(), null, false, List.of(), null, null,
            List.of(new CatalogOption("security_barrier", "true")), View.CheckOption.LOCAL, null);
        Sequence sequence = new Sequence(name("app", "s"), INTEGER, 1, 1, 1, 10, false, List.of(), null, false, List.of(), 5, null, null, null, false);
        Column identity = new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.ALWAYS, Column.Generation.NONE, true, null, null, null,
            new Column.IdentitySequence(name("app", "t_id_seq"), 100, 2, 1, 1000, 7, true, INTEGER, null, false, null), true, null, false, false, null, false);
        Table table = table("t", List.of(identity), List.of());
        Table typed = new Table(name("app", "typed"), Table.Type.ORDINARY, false, false, null, null, null, List.of(column("a", INTEGER, null)), List.of(), List.of(), List.of(), null,
            false, List.of(), null, null, List.of(), name("app", "pair"), List.of(), null, false, false, List.of());
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view, sequence, table, typed), null);

        assertThat(SchemaRenderer.render(model, defaults())).contains(
            "CREATE VIEW app.v WITH (security_barrier='true') AS\nSELECT 1 AS a\n  WITH LOCAL CHECK OPTION;",
            "CREATE SEQUENCE app.s AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 10 CACHE 5;",
            "id integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME app.t_id_seq START WITH 100 INCREMENT BY 2 MINVALUE 1 MAXVALUE 1000 CACHE 7 CYCLE) NOT NULL",
            "CREATE TABLE app.typed OF app.pair;");
        assertThat(SchemaRenderer.render(model, builder().views(CodeMode.SIGNATURES).build())).contains("CREATE VIEW app.v WITH (security_barrier='true') AS\n")
            .doesNotContain("CHECK OPTION");
        assertThat(SchemaRenderer.render(model, builder().viewOptions(false).sequenceOptions(false).typedTables(false).build())).contains(
            "CREATE VIEW app.v AS\nSELECT 1 AS a;", "MAXVALUE 10;", "id integer GENERATED ALWAYS AS IDENTITY NOT NULL", "CREATE TABLE app.typed (\n  a integer\n);");
    }

    /** The default options without the session preamble, which most of these files leave out to stay short. */
    private static RenderOptions defaults()
    {
        return builder().build();
    }

    private static RenderOptions.Builder builder()
    {
        return RenderOptions.builder().sessionPreamble(false);
    }

    @Test
    void theFileStartsWithTheSessionSettingsAndTheSearchPathOfTheLoad()
    {
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app")), "\"$user\", public");

        assertThat(SchemaRenderer.render(model, RenderOptions.defaults())).isEqualTo("""
            SET check_function_bodies = off;
            SET client_min_messages = warning;
            SET search_path = "$user", public;

            CREATE SCHEMA IF NOT EXISTS app;
            """);
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app")), ""), RenderOptions.defaults()))
            .contains("SET search_path = '';");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app")), "\"\""), RenderOptions.defaults()))
            .contains("SET search_path = '';");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app")), "\"\", public"), RenderOptions.defaults()))
            .contains("SET search_path = '', public;");
        // Each name as quote_ident writes it: what SET wrote stays as it is; what set_config or a connection parameter set is quoted where it needs to be.
        assertThat(PostgresRenderer.searchPath("public, \"\"")).isEqualTo("public, ''");
        assertThat(PostgresRenderer.searchPath("\"a,\"\"b\", \"\", \"$user\"")).isEqualTo("\"a,\"\"b\", '', \"$user\"");
        assertThat(PostgresRenderer.searchPath("\"a,\"\"b\",public")).isEqualTo("\"a,\"\"b\", public");
        assertThat(PostgresRenderer.searchPath("my-app")).isEqualTo("\"my-app\"");
        assertThat(PostgresRenderer.searchPath("$user, public")).isEqualTo("\"$user\", public");
        assertThat(PostgresRenderer.searchPath("app;DROP/**/TABLE/**/x")).isEqualTo("\"app;drop/**/table/**/x\"");
        assertThat(PostgresRenderer.searchPath(" App ,\t\"App\" , ab\"c")).isEqualTo("app, \"App\", \"ab\"\"c\"");
        assertThat(PostgresRenderer.searchPath("select, schema, _x1, 1x, \"user\"")).isEqualTo("\"select\", schema, _x1, \"1x\", \"user\"");
        assertThat(PostgresRenderer.searchPath("  ")).isEqualTo("''");
        for (String invalid : List.of("a b", "a,", "a,,b", "\"a", ",a")) {
            assertThatThrownBy(() -> PostgresRenderer.searchPath(invalid)).as(invalid).isInstanceOf(SchemaRenderException.class);
        }
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(), "public"), RenderOptions.defaults())).isEmpty();
    }

    @Test
    void constraintsThatACreateTableWouldChangeOrThatTablesNeedOfEachOtherComeAfterTheTables()
    {
        Table.Constraint primaryKey = constraint("p_pkey", Table.ConstraintType.PRIMARY_KEY, "PRIMARY KEY (id)", null, true, true);
        Table.Constraint duplicate = constraint("p_dup", Table.ConstraintType.UNIQUE, "UNIQUE (id)", null, true, true);
        Table.Constraint notValid = constraint("p_check", Table.ConstraintType.CHECK, "CHECK ((id > 0)) NOT VALID", null, true, false);
        Table parent = new Table(name("app", "p"), Table.Type.ORDINARY, false, false, null, null, null,
            List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true, null, null, null, null, true, null, false, false, null, false)),
            List.of(primaryKey, duplicate, notValid), List.of(), List.of(), null, false, List.of(), null, null, List.of(), null, List.of(), null, false, false, List.of());
        Table child = new Table(name("app", "c"), Table.Type.ORDINARY, false, false, null, null, null,
            List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true, null, null, null, null, false, null, false, false, null, false),
                column("extra", INTEGER, null)),
            List.of(constraint("p_check", Table.ConstraintType.CHECK, "CHECK ((id > 0)) NOT VALID", null, false, false)), List.of(), List.of(parent.name()), null, false,
            List.of(new Reference(ObjectKind.TABLE, parent.name(), List.of(), Reference.Reason.INHERITANCE)), null, null, List.of(), null, List.of(), null, false, false, List.of());
        Table referencing = new Table(name("app", "r"), Table.Type.ORDINARY, false, false, null, null, null, List.of(column("pid", INTEGER, null)),
            List.of(constraint("r_p_fkey", Table.ConstraintType.FOREIGN_KEY, "FOREIGN KEY (pid) REFERENCES app.p(id)", parent.name(), true, true)), List.of(), List.of(), null,
            false, List.of(new Reference(ObjectKind.TABLE, parent.name(), List.of(), Reference.Reason.FOREIGN_KEY)), null, null, List.of(), null, List.of(), null, false, false, List.of());
        Sequence sequence = new Sequence(name("app", "r_pid_seq"), INTEGER, 1, 1, 1, 2147483647, false, List.of(), null, false, List.of(), 1,
            new Sequence.OwnedBy(referencing.name(), new Identifier("pid", "pid")), null, null, false);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(referencing, sequence, child, parent), null);

        assertThat(SchemaRenderer.render(model, defaults())).isEqualTo("""
            CREATE SEQUENCE app.r_pid_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

            CREATE TABLE app.p (
              id integer NOT NULL,
              CONSTRAINT p_pkey PRIMARY KEY (id)
            );

            CREATE TABLE app.c (
              extra integer
            ) INHERITS (app.p);

            CREATE TABLE app.r (
              pid integer
            );

            ALTER TABLE app.p ADD CONSTRAINT p_check CHECK ((id > 0)) NOT VALID;

            ALTER TABLE app.p ADD CONSTRAINT p_dup UNIQUE (id);

            ALTER TABLE app.r ADD CONSTRAINT r_p_fkey FOREIGN KEY (pid) REFERENCES app.p(id);

            ALTER SEQUENCE app.r_pid_seq OWNED BY app.r.pid;
            """);
        assertThat(SchemaRenderer.render(model, builder().separateConstraints(false).inheritedColumns(true).sequenceOptions(false).order(RenderOrder.CANONICAL).build()))
            .contains("  CONSTRAINT p_dup UNIQUE (id),\n  CONSTRAINT p_check CHECK ((id > 0)) NOT VALID\n);", "CREATE TABLE app.c (\n  id integer NOT NULL,\n  extra integer,",
                "  CONSTRAINT r_p_fkey FOREIGN KEY (pid) REFERENCES app.p(id)\n);")
            .doesNotContain("ALTER");
    }

    private static Table.Constraint constraint(String name, Table.ConstraintType type, String definition, @Nullable ObjectName referenced, boolean local, boolean validated)
    {
        return new Table.Constraint(new Identifier(name, name), type, definition, referenced, referenced == null ? null : referenced.sql(), null, 1, false, local, validated, false, List.of(),
            List.of(), List.of());
    }

    private static Table table(String name, List<Column> columns, List<Reference> dependsOn)
    {
        return new Table(name("app", name), Table.Type.ORDINARY, false, false, null, null, null, columns, List.of(), List.of(), List.of(), null, false, dependsOn, null, null,
            List.of(), null, List.of(), null, false, false, List.of());
    }

    private static Routine setReturning(DataType argument, int argumentOrder)
    {
        return new Routine(name("app", "rows"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(new Identifier("a", "a"), Routine.Mode.IN, argument, null)), INTEGER, true,
            null, null, argumentOrder, null, null, null, null, null, null, false, List.of(), null, null, null, null);
    }

    private static Schema schema(String name)
    {
        return new Schema(new ObjectName(name, name, name, name), null, null, false, List.of(), null, null);
    }

    private static ObjectName name(String schema, String name)
    {
        return new ObjectName(schema, name, schema, name);
    }

    private static Column column(String name, DataType type, @Nullable String comment)
    {
        return new Column(new Identifier(name, name), type, null, Column.Identity.NONE, Column.Generation.NONE, false, null, null, comment, null, true, null, false, false, null, false);
    }
}

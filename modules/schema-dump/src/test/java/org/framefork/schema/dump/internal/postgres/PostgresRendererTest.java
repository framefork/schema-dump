package org.framefork.schema.dump.internal.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Domain;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.SchemaRenderer;
import org.framefork.schema.dump.Sequence;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.View;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class PostgresRendererTest
{

    private static final DataType INTEGER = new DataType("integer", name("pg_catalog", "int4"), false, null);
    private static final DataType TEXT = new DataType("text", name("pg_catalog", "text"), false, null);
    private static final DataType AMOUNT = new DataType("app.amount", name("app", "amount"), false, null);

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
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("app.odd[]", name("app", "_odd_1"), false, name("app", "odd")))).isEqualTo("-- @array-type app.odd _odd_1");
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("app.odd[]", name("app", "_odd"), false, name("app", "odd")))).isNull();
        assertThat(PostgresRenderer.arrayTypeAnnotation(new DataType("integer[]", name("pg_catalog", "_int4"), false, name("pg_catalog", "int4")))).isNull();
        assertThat(PostgresRenderer.arrayTypeAnnotation(INTEGER)).isNull();
    }

    /** Without views, a selected view whose rows a rendered function returns has only its columns, as a dependency. */
    @Test
    void aViewThatOnlyAFunctionNeedsIsADependencyWithoutViews()
    {
        View view = new View(name("app", "totals"), false, List.of(column("total", AMOUNT, "the total")), "SELECT 1 AS total", List.of(), "the totals", false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), Reference.Reason.COLUMN_TYPE)), null, null);
        Routine function = new Routine(name("app", "totals_of"), Routine.Type.FUNCTION, List.of(), new DataType("app.totals", name("app", "totals"), false, null), true,
            view.name(), null, 1, null, null, null, null, null, null, false, List.of(new Reference(ObjectKind.VIEW, view.name(), Reference.Reason.ROW_TYPE)), null, null);
        Domain amount = new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", false, List.of());
        Domain unused = new Domain(name("other", "unused"), INTEGER, null, false, List.of(), null, null, true, List.of());
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(schema("app"), amount, unused, function, view));

        String withoutViews = SchemaRenderer.render(model, RenderOptions.builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).annotations(true).columnAnnotations(true).build());

        assertThat(withoutViews).isEqualTo("""
            CREATE SCHEMA IF NOT EXISTS app;

            CREATE DOMAIN app.amount AS integer;
            COMMENT ON DOMAIN app.amount IS 'an amount';

            CREATE FUNCTION app.totals_of() RETURNS SETOF app.totals LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

            -- @column total app.amount
            -- @not-generated
            CREATE VIEW app.totals AS
            /* body not dumped */
            SELECT
              NULL::app.amount AS total
            WHERE false;
            """);
        assertThat(SchemaRenderer.render(model, RenderOptions.builder().views(CodeMode.NONE).routines(CodeMode.NONE).build()))
            .isEqualTo("CREATE SCHEMA IF NOT EXISTS app;\n\nCREATE DOMAIN app.amount AS integer;\nCOMMENT ON DOMAIN app.amount IS 'an amount';\n");
        assertThat(SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.NONE).build())).contains("""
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
        Sequence sequence = new Sequence(name("app", "t_id_seq"), INTEGER, 1, 1, 1, 2147483647, false, List.of(name("app", "t")), null, false);
        Table table = new Table(name("app", "t"), Table.Type.ORDINARY, false, false, null, null, null,
            List.of(new Column(new Identifier("id", "id"), INTEGER, null, Column.Identity.NONE, Column.Generation.NONE, true, "nextval('t_id_seq'::regclass)", null, null)),
            List.of(), List.of(), List.of(), null, false, List.of(), null, null, List.of());

        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(sequence, table)), RenderOptions.defaults()))
            .contains("CREATE SEQUENCE app.t_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(sequence)), RenderOptions.defaults())).isEmpty();
    }

    @Test
    void aRoutineWithoutItsBodyGetsAPlaceholderThatItsLanguageTakes()
    {
        Routine scalar = new Routine(name("app", "f"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(new Identifier("a", "a"), Routine.Mode.IN, TEXT, "'x'::text")),
            INTEGER, false, null, 2, 1, null, "CREATE OR REPLACE FUNCTION app.f(a text DEFAULT 'x'::text)\n RETURNS integer\n LANGUAGE sql\nAS $function$SELECT 1$function$\n",
            "a text DEFAULT 'x'::text", "integer", null, null, false, List.of(), null, null);
        DataType any = new DataType("\"any\"", name("pg_catalog", "any"), true, null);
        Routine internal = new Routine(name("app", "g"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(null, Routine.Mode.IN, any, null)), INTEGER, false, null, null, 2,
            null, null, null, null, null, null, false, List.of(), null, null);
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(scalar, internal));

        assertThat(SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).annotations(true).build())).isEqualTo("""
            -- @overload 2
            CREATE FUNCTION app.f(a text DEFAULT 'x'::text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

            CREATE FUNCTION app.g("any") RETURNS integer LANGUAGE internal AS $$any_in$$;
            """);
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(scalar)), RenderOptions.builder().annotations(true).build())).isEqualTo("""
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
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(first, second));

        assertThat(SchemaRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).annotations(true).build())).isEqualTo("""
            -- @table
            CREATE FUNCTION app.rows(a integer) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

            CREATE FUNCTION app.rows(a text) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;
            """);
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(first)), RenderOptions.builder().routines(CodeMode.SIGNATURES).annotations(true).build()))
            .doesNotContain("@table");
    }

    @Test
    void withoutAnnotationsOnlyTheColumnAnnotationsStay()
    {
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(setReturning(TEXT, 5), setReturning(INTEGER, 3), totalsView(), totalsOf(), amount()));

        String rendered = SchemaRenderer.render(model, RenderOptions.builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).columnAnnotations(true).build());

        assertThat(rendered).doesNotContain("@table", "@not-generated").contains("-- @column total app.amount\nCREATE VIEW app.totals AS");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(setReturning(TEXT, 5), setReturning(INTEGER, 3))),
            RenderOptions.builder().routines(CodeMode.SIGNATURES).build())).doesNotContain("--");
    }

    @Test
    void theDependencyModeDecidesWhetherTheFileHoldsTheObjectsThatTheRenderedOnesNeed()
    {
        Domain unselected = new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", true, List.of());
        SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(totalsView(), totalsOf(), unselected));
        RenderOptions.Builder withoutViews = RenderOptions.builder().views(CodeMode.NONE).routines(CodeMode.SIGNATURES).annotations(true);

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
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(amount(), totalsView())), RenderOptions.builder()
            .dependencies(DependencyRenderMode.FAIL).build())).contains("CREATE VIEW app.totals");
    }

    private static Domain amount()
    {
        return new Domain(name("app", "amount"), INTEGER, null, false, List.of(), null, "an amount", false, List.of());
    }

    private static View totalsView()
    {
        return new View(name("app", "totals"), false, List.of(column("total", AMOUNT, "the total")), "SELECT 1 AS total", List.of(), "the totals", false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), Reference.Reason.COLUMN_TYPE)), null, null);
    }

    private static Routine totalsOf()
    {
        return new Routine(name("app", "totals_of"), Routine.Type.FUNCTION, List.of(), new DataType("app.totals", name("app", "totals"), false, null), true,
            name("app", "totals"), null, 1, null, null, null, null, null, null, false, List.of(new Reference(ObjectKind.VIEW, name("app", "totals"), Reference.Reason.ROW_TYPE)),
            null, null);
    }

    @Test
    void aReferenceToAnObjectThatTheModelDoesNotHoldFailsNamingBoth()
    {
        View view = new View(name("app", "v"), false, List.of(column("a", AMOUNT, null)), "SELECT 1", List.of(), null, false,
            List.of(new Reference(ObjectKind.DOMAIN, AMOUNT.name(), Reference.Reason.COLUMN_TYPE)), null, null);

        assertThatThrownBy(() -> SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view)), RenderOptions.defaults()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The view app.v depends on the domain app.amount, which the model does not hold. Load the model with the dependency mode load, or render it with"
                + " the dependency mode skip")
            .asInstanceOf(InstanceOfAssertFactories.throwable(SchemaRenderException.class))
            .extracting(SchemaRenderException::missingDependencies, InstanceOfAssertFactories.list(SchemaRenderException.MissingDependency.class))
            .containsExactly(new SchemaRenderException.MissingDependency(view, view.dependsOn().getFirst()));
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view)), RenderOptions.builder().dependencies(DependencyRenderMode.SKIP).build()))
            .isEqualTo("CREATE VIEW app.v AS\nSELECT 1;\n");
        assertThat(SchemaRenderer.render(new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(view)), RenderOptions.builder().views(CodeMode.NONE).build())).isEmpty();
    }

    private static Routine setReturning(DataType argument, int argumentOrder)
    {
        return new Routine(name("app", "rows"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(new Identifier("a", "a"), Routine.Mode.IN, argument, null)), INTEGER, true,
            null, null, argumentOrder, null, null, null, null, null, null, false, List.of(), null, null);
    }

    private static Schema schema(String name)
    {
        return new Schema(new ObjectName(name, name, name, name), null);
    }

    private static ObjectName name(String schema, String name)
    {
        return new ObjectName(schema, name, schema, name);
    }

    private static Column column(String name, DataType type, @Nullable String comment)
    {
        return new Column(new Identifier(name, name), type, null, Column.Identity.NONE, Column.Generation.NONE, false, null, null, comment);
    }
}

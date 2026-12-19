package org.framefork.schema.dump.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.SchemaRenderException;
import org.junit.jupiter.api.Test;

class RenderedFileTest
{

    @Test
    void ordersTablesBeforeViewsEachBySchemaThenName()
    {
        List<RenderedObject> objects = List.of(
            RenderedObject.view("app", "order_totals", List.of(), "CREATE VIEW `app`.`order_totals` AS select 1"),
            RenderedObject.table("reporting", "daily", "CREATE TABLE `reporting`.`daily` (`id` int)"),
            RenderedObject.table("app", "orders", "CREATE TABLE `app`.`orders` (`id` int)"),
            RenderedObject.view("app", "active_orders", List.of(), "CREATE VIEW `app`.`active_orders` AS select 1"),
            RenderedObject.table("app", "order_items", "CREATE TABLE `app`.`order_items` (`id` int)"),
            RenderedObject.view("analytics", "z_last", List.of(), "CREATE VIEW `analytics`.`z_last` AS select 1"));

        List<String> expected = List.of("app.order_items", "app.orders", "reporting.daily", "analytics.z_last", "app.active_orders", "app.order_totals");
        Random random = new Random(42);
        for (int i = 0; i < 10; i++) {
            List<RenderedObject> shuffled = new ArrayList<>(objects);
            Collections.shuffle(shuffled, random);
            assertThat(RenderedFile.sorted(shuffled, RenderOrder.CANONICAL)).extracting(o -> o.schema() + "." + o.name()).containsExactlyElementsOf(expected);
            assertThat(RenderedFile.join(shuffled, RenderOrder.CANONICAL)).isEqualTo(RenderedFile.join(objects, RenderOrder.CANONICAL));
        }
    }

    @Test
    void ordersEveryKindInCanonicalOrder()
    {
        List<RenderedObject> objects = everyKind();
        Collections.shuffle(objects, new Random(7));

        assertThat(ObjectKind.values()).containsExactly(ObjectKind.SCHEMA, ObjectKind.TYPE, ObjectKind.DOMAIN, ObjectKind.SEQUENCE, ObjectKind.TABLE, ObjectKind.FUNCTION,
            ObjectKind.PROCEDURE, ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW, ObjectKind.EXTENSION, ObjectKind.FOREIGN_DATA_WRAPPER, ObjectKind.FOREIGN_SERVER,
            ObjectKind.TRIGGER, ObjectKind.RULE, ObjectKind.EVENT);
        assertThat(RenderedFile.sorted(objects, RenderOrder.CANONICAL)).extracting(RenderedObject::name).containsExactlyElementsOf(names(StatementKind.SCHEMA,
            StatementKind.TYPE, StatementKind.DOMAIN, StatementKind.SEQUENCE, StatementKind.TABLE, StatementKind.FUNCTION, StatementKind.PROCEDURE, StatementKind.VIEW,
            StatementKind.MATERIALIZED_VIEW, StatementKind.EXTENSION, StatementKind.FOREIGN_DATA_WRAPPER, StatementKind.FOREIGN_SERVER, StatementKind.TRIGGER,
            StatementKind.RULE, StatementKind.EVENT, StatementKind.CONSTRAINT, StatementKind.FOREIGN_KEY, StatementKind.SEQUENCE_OWNER, StatementKind.INDEX, StatementKind.SEQUENCE_VALUE, StatementKind.POLICY,
            StatementKind.GRANT));
    }

    /** Two statements of every kind, {@code a_<kind>} and {@code b_<kind>}, in the schema {@code app}, those of another object belonging to {@code app.t}. */
    private static List<RenderedObject> everyKind()
    {
        List<RenderedObject> objects = new ArrayList<>();
        for (StatementKind kind : StatementKind.values()) {
            if (kind == StatementKind.SCHEMA) {
                objects.add(RenderedObject.of(ObjectKind.SCHEMA, "app", "app", "COMMENT ON SCHEMA app"));
                continue;
            }
            for (String prefix : List.of("b_", "a_")) {
                objects.add(new RenderedObject(kind, "app", kind.ownedByAnother() ? "t" : "", prefix + kind.name().toLowerCase(java.util.Locale.ROOT), List.of(), "CREATE " + kind,
                    List.of()));
            }
        }
        return objects;
    }

    /** The names of {@link #everyKind()} in the order of the kinds. */
    private static List<String> names(StatementKind... kinds)
    {
        List<String> names = new ArrayList<>();
        for (StatementKind kind : kinds) {
            if (kind == StatementKind.SCHEMA) {
                names.add("app");
                continue;
            }
            names.add("a_" + kind.name().toLowerCase(java.util.Locale.ROOT));
            names.add("b_" + kind.name().toLowerCase(java.util.Locale.ROOT));
        }
        return names;
    }

    @Test
    void failsOnAnObjectOfAnyKindThatIsThereTwice()
    {
        assertThatThrownBy(() -> RenderedFile.join(List.of(
            RenderedObject.of(ObjectKind.MATERIALIZED_VIEW, "app", "totals", "CREATE MATERIALIZED VIEW a"),
            RenderedObject.of(ObjectKind.MATERIALIZED_VIEW, "app", "totals", "CREATE MATERIALIZED VIEW b")), RenderOrder.CANONICAL))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The materialized view app.totals is in the file twice");
        assertThat(RenderedFile.join(List.of(
            RenderedObject.of(ObjectKind.TYPE, "app", "status", "CREATE TYPE a"),
            RenderedObject.of(ObjectKind.DOMAIN, "app", "status", "CREATE DOMAIN b")), RenderOrder.CANONICAL))
            .isEqualTo("CREATE TYPE a;\n\nCREATE DOMAIN b;\n");
    }

    @Test
    void joinsWithHeadersTerminatorsABlankLineBetweenObjectsAndALineBreakAtTheEnd()
    {
        String joined = RenderedFile.join(List.of(
            RenderedObject.view("app", "order_totals", List.of("-- @column `id` int NOT NULL", "-- @column `total` int DEFAULT NULL"),
                "CREATE VIEW `app`.`order_totals` AS select 1"),
            RenderedObject.table("app", "orders", "CREATE TABLE `app`.`orders` (\n  `id` int NOT NULL\n)")), RenderOrder.CANONICAL);

        assertThat(joined).isEqualTo("""
            CREATE TABLE `app`.`orders` (
              `id` int NOT NULL
            );

            -- @column `id` int NOT NULL
            -- @column `total` int DEFAULT NULL
            CREATE VIEW `app`.`order_totals` AS select 1;
            """);
    }

    @Test
    void theArgumentTypesInTheNameTellOverloadsApart()
    {
        assertThat(RenderedFile.join(List.of(
            RenderedObject.of(ObjectKind.FUNCTION, "app", "add(text)", "CREATE FUNCTION b"),
            RenderedObject.of(ObjectKind.FUNCTION, "app", "add(integer)", "CREATE FUNCTION a")), RenderOrder.CANONICAL))
            .isEqualTo("CREATE FUNCTION a;\n\nCREATE FUNCTION b;\n");
    }

    @Test
    void aSchemaIsNamedByItself()
    {
        assertThatThrownBy(() -> RenderedObject.of(ObjectKind.SCHEMA, "app", "orders", "COMMENT ON SCHEMA app"))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("orders");
    }

    @Test
    void joinsNothingIntoAnEmptyFile()
    {
        assertThat(RenderedFile.join(List.of(), RenderOrder.LOAD)).isEmpty();
    }

    @Test
    void ordersByCodePointNotByUtf16Unit()
    {
        // U+FFFD sorts before U+1F600 by code point, but after its first UTF-16 unit (0xD83D) by String.compareTo.
        String replacement = "�";
        String emoji = "😀";
        assertThat(replacement.compareTo(emoji)).isPositive();

        assertThat(RenderedFile.sorted(List.of(RenderedObject.table("app", emoji, "CREATE TABLE b"), RenderedObject.table("app", replacement, "CREATE TABLE a")), RenderOrder.CANONICAL))
            .extracting(RenderedObject::name)
            .containsExactly(replacement, emoji);
        assertThat(RenderedFile.compareCodePoints("ab", "abc")).isNegative();
        assertThat(RenderedFile.compareCodePoints("abc", "abc")).isZero();
    }

    @Test
    void failsOnAnObjectThatIsThereTwice()
    {
        for (RenderOrder order : RenderOrder.values()) {
            assertThatThrownBy(() -> RenderedFile.join(List.of(RenderedObject.table("app", "orders", "CREATE TABLE a"), RenderedObject.table("app", "orders", "CREATE TABLE b")), order))
                .isInstanceOf(SchemaRenderException.class)
                .hasMessage("The table app.orders is in the file twice");
        }
    }

    @Test
    void aTableAndAViewMayShareANameAcrossKinds()
    {
        assertThat(RenderedFile.join(List.of(RenderedObject.table("app", "orders", "CREATE TABLE a"), RenderedObject.view("app", "orders", List.of(), "CREATE VIEW b")), RenderOrder.CANONICAL))
            .isEqualTo("CREATE TABLE a;\n\nCREATE VIEW b;\n");
    }

    @Test
    void rejectsAStatementWithItsTerminatorAndAMultiLineHeader()
    {
        assertThatThrownBy(() -> RenderedObject.table("app", "orders", "CREATE TABLE a;"))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("must not end with ';'");
        assertThatThrownBy(() -> RenderedObject.view("app", "v", List.of("-- @column `a` int\n-- @column `b` int"), "CREATE VIEW v"))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("spans more than one line");
    }

    @Test
    void theLoadOrderPrefersKindsWithSequencesBeforeTypesThenSchemaThenName()
    {
        List<RenderedObject> objects = everyKind();
        objects.add(RenderedObject.table("other", "a_table", "CREATE TABLE c"));
        List<String> expected = new ArrayList<>(names(StatementKind.SCHEMA, StatementKind.EXTENSION, StatementKind.FOREIGN_DATA_WRAPPER, StatementKind.FOREIGN_SERVER,
            StatementKind.SEQUENCE, StatementKind.TYPE, StatementKind.DOMAIN, StatementKind.TABLE, StatementKind.CONSTRAINT, StatementKind.INDEX, StatementKind.FOREIGN_KEY,
            StatementKind.SEQUENCE_OWNER, StatementKind.SEQUENCE_VALUE, StatementKind.FUNCTION, StatementKind.PROCEDURE, StatementKind.VIEW, StatementKind.MATERIALIZED_VIEW, StatementKind.TRIGGER,
            StatementKind.RULE, StatementKind.EVENT, StatementKind.POLICY, StatementKind.GRANT).stream().map(name -> "app." + name).toList());
        expected.add(expected.indexOf("app.b_table") + 1, "other.a_table");
        Random random = new Random(11);
        for (int i = 0; i < 10; i++) {
            Collections.shuffle(objects, random);
            assertThat(RenderedFile.sorted(objects, RenderOrder.LOAD)).extracting(o -> o.schema() + "." + o.name()).containsExactlyElementsOf(expected);
        }
    }

    @Test
    void theLoadOrderPutsAnObjectAfterWhatItNeedsAndAfterItsSchema()
    {
        RenderedObject schema = RenderedObject.of(ObjectKind.SCHEMA, "z", "z", "CREATE SCHEMA z");
        RenderedObject base = RenderedObject.of(ObjectKind.DOMAIN, "z", "base", "CREATE DOMAIN z.base AS integer");
        RenderedObject derived = needing(RenderedObject.of(ObjectKind.DOMAIN, "a", "derived", "CREATE DOMAIN a.derived AS z.base"), base.id());
        RenderedObject view = RenderedObject.of(ObjectKind.VIEW, "a", "v", "CREATE VIEW a.v");
        RenderedObject function = needing(RenderedObject.of(ObjectKind.FUNCTION, "a", "f(integer)", "CREATE FUNCTION a.f(integer)"), view.id());
        RenderedObject table = needing(RenderedObject.table("a", "t", "CREATE TABLE a.t"), derived.id(), new RenderedObject.Id(ObjectKind.TABLE, "a", "not_in_the_file"),
            new RenderedObject.Id(ObjectKind.TABLE, "a", "t"));
        List<RenderedObject> objects = new ArrayList<>(List.of(schema, base, derived, view, function, table));
        Random random = new Random(3);
        for (int i = 0; i < 10; i++) {
            Collections.shuffle(objects, random);
            assertThat(RenderedFile.sorted(objects, RenderOrder.LOAD)).extracting(o -> o.schema() + "." + o.name())
                .containsExactly("z.z", "z.base", "a.derived", "a.t", "a.v", "a.f(integer)");
            assertThat(RenderedFile.sorted(objects, RenderOrder.CANONICAL)).extracting(o -> o.schema() + "." + o.name())
                .containsExactly("z.z", "a.derived", "z.base", "a.t", "a.f(integer)", "a.v");
        }
    }

    @Test
    void theLoadOrderFailsOnACycleAndNamesIt()
    {
        RenderedObject.Id a = new RenderedObject.Id(ObjectKind.VIEW, "app", "a");
        RenderedObject.Id b = new RenderedObject.Id(ObjectKind.FUNCTION, "app", "b()");
        RenderedObject.Id c = new RenderedObject.Id(ObjectKind.VIEW, "app", "c");
        List<RenderedObject> objects = List.of(
            needing(RenderedObject.view("app", "a", List.of(), "CREATE VIEW app.a"), b),
            needing(RenderedObject.of(ObjectKind.FUNCTION, "app", "b()", "CREATE FUNCTION app.b()"), c),
            needing(RenderedObject.view("app", "c", List.of(), "CREATE VIEW app.c"), a),
            needing(RenderedObject.view("app", "d", List.of(), "CREATE VIEW app.d"), a),
            RenderedObject.table("app", "t", "CREATE TABLE app.t"));

        assertThatThrownBy(() -> RenderedFile.join(objects, RenderOrder.LOAD))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The objects of the file need each other in a cycle, which the render order load cannot write: the function app.b(), which needs the view app.c,"
                + " which needs the view app.a, which needs the function app.b(). Leave one of them out of the load, with the excludes or the kinds");
        assertThat(RenderedFile.join(objects, RenderOrder.CANONICAL)).startsWith("CREATE TABLE app.t;\n\nCREATE FUNCTION app.b();\n\nCREATE VIEW app.a;");
    }

    @Test
    void everyStatementKindHasAPlaceInTheLoadOrderAndTheModelKindsKeepTheirCanonicalOrder()
    {
        assertThat(StatementKind.LOAD).containsExactlyInAnyOrder(StatementKind.values());
        List<StatementKind> modelKinds = Arrays.stream(ObjectKind.values()).map(StatementKind::of).toList();
        assertThat(Arrays.asList(StatementKind.values()).subList(0, modelKinds.size())).isEqualTo(modelKinds);
        assertThat(Arrays.stream(StatementKind.values()).filter(StatementKind::ownedByAnother).toList())
            .containsExactly(StatementKind.TRIGGER, StatementKind.RULE, StatementKind.CONSTRAINT, StatementKind.FOREIGN_KEY, StatementKind.SEQUENCE_OWNER, StatementKind.INDEX,
                StatementKind.SEQUENCE_VALUE, StatementKind.POLICY, StatementKind.GRANT);
    }

    @Test
    void foreignKeysOfTablesThatReferenceEachOtherComeAfterBothTablesAndShareNamesAcrossTables()
    {
        RenderedObject orders = RenderedObject.table("app", "orders", "CREATE TABLE app.orders (customer int)");
        RenderedObject customers = RenderedObject.table("app", "customers", "CREATE TABLE app.customers (last_order int)");
        RenderedObject function = RenderedObject.of(ObjectKind.FUNCTION, "app", "f()", "CREATE FUNCTION app.f()");
        RenderedObject ordersKey = RenderedObject.ownedBy(orders, StatementKind.FOREIGN_KEY, "fk", "ALTER TABLE app.orders ADD CONSTRAINT fk FOREIGN KEY …",
            Reference.Reason.FOREIGN_KEY, List.of(customers.id()));
        RenderedObject customersKey = RenderedObject.ownedBy(customers, StatementKind.FOREIGN_KEY, "fk", "ALTER TABLE app.customers ADD CONSTRAINT fk FOREIGN KEY …",
            Reference.Reason.FOREIGN_KEY, List.of(orders.id()));
        List<RenderedObject> objects = new ArrayList<>(List.of(orders, customers, function, ordersKey, customersKey));
        Random random = new Random(5);
        for (int i = 0; i < 10; i++) {
            Collections.shuffle(objects, random);
            assertThat(RenderedFile.sorted(objects, RenderOrder.LOAD)).extracting(object -> object.id().toString())
                .containsExactly("table app.customers", "table app.orders", "foreign key fk of app.customers", "foreign key fk of app.orders", "function app.f()");
        }
        assertThat(ordersKey.dependsOn()).containsExactly(new RenderedObject.Edge(orders.id(), Reference.Reason.FOREIGN_KEY),
            new RenderedObject.Edge(customers.id(), Reference.Reason.FOREIGN_KEY));
    }

    @Test
    void aStatementOfAnotherObjectNamesItsOwnerAndTheStatementOfAModelObjectDoesNot()
    {
        assertThatThrownBy(() -> new RenderedObject(StatementKind.FOREIGN_KEY, "app", "", "fk", List.of(), "ALTER TABLE app.t ADD CONSTRAINT fk", List.of()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("needs the object it belongs to");
        assertThatThrownBy(() -> new RenderedObject(StatementKind.TABLE, "app", "other", "t", List.of(), "CREATE TABLE app.t", List.of()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("belongs to no other object");
    }

    private static RenderedObject needing(RenderedObject object, RenderedObject.Id... needs)
    {
        return object.withDependsOn(Arrays.stream(needs).map(id -> new RenderedObject.Edge(id, Reference.Reason.RELATION_USAGE)).toList());
    }

}

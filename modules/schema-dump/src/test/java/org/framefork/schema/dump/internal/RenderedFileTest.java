package org.framefork.schema.dump.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.framefork.schema.dump.ObjectKind;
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
            assertThat(RenderedFile.sorted(shuffled)).extracting(o -> o.schema() + "." + o.name()).containsExactlyElementsOf(expected);
            assertThat(RenderedFile.join(shuffled)).isEqualTo(RenderedFile.join(objects));
        }
    }

    @Test
    void ordersEveryKindInLoadOrder()
    {
        List<RenderedObject> objects = new ArrayList<>();
        for (ObjectKind kind : ObjectKind.values()) {
            if (kind == ObjectKind.SCHEMA) {
                objects.add(RenderedObject.of(kind, "app", "app", "COMMENT ON SCHEMA app"));
                continue;
            }
            objects.add(RenderedObject.of(kind, "app", "b_" + kind.name().toLowerCase(java.util.Locale.ROOT), "CREATE " + kind + " b"));
            objects.add(RenderedObject.of(kind, "app", "a_" + kind.name().toLowerCase(java.util.Locale.ROOT), "CREATE " + kind + " a"));
        }
        Collections.shuffle(objects, new Random(7));

        assertThat(ObjectKind.values()).containsExactly(ObjectKind.SCHEMA, ObjectKind.TYPE, ObjectKind.DOMAIN, ObjectKind.SEQUENCE,
            ObjectKind.TABLE, ObjectKind.FUNCTION, ObjectKind.PROCEDURE, ObjectKind.VIEW, ObjectKind.MATERIALIZED_VIEW);
        assertThat(RenderedFile.sorted(objects)).extracting(RenderedObject::name).containsExactly(
            "app", "a_type", "b_type", "a_domain", "b_domain", "a_sequence", "b_sequence", "a_table", "b_table", "a_function", "b_function", "a_procedure", "b_procedure",
            "a_view", "b_view", "a_materialized_view", "b_materialized_view");
    }

    @Test
    void failsOnAnObjectOfAnyKindThatIsThereTwice()
    {
        assertThatThrownBy(() -> RenderedFile.join(List.of(
            RenderedObject.of(ObjectKind.MATERIALIZED_VIEW, "app", "totals", "CREATE MATERIALIZED VIEW a"),
            RenderedObject.of(ObjectKind.MATERIALIZED_VIEW, "app", "totals", "CREATE MATERIALIZED VIEW b"))))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The materialized view app.totals is in the file twice");
        assertThat(RenderedFile.join(List.of(
            RenderedObject.of(ObjectKind.TYPE, "app", "status", "CREATE TYPE a"),
            RenderedObject.of(ObjectKind.DOMAIN, "app", "status", "CREATE DOMAIN b"))))
            .isEqualTo("CREATE TYPE a;\n\nCREATE DOMAIN b;\n");
    }

    @Test
    void joinsWithHeadersTerminatorsABlankLineBetweenObjectsAndALineBreakAtTheEnd()
    {
        String joined = RenderedFile.join(List.of(
            RenderedObject.view("app", "order_totals", List.of("-- @column `id` int NOT NULL", "-- @column `total` int DEFAULT NULL"),
                "CREATE VIEW `app`.`order_totals` AS select 1"),
            RenderedObject.table("app", "orders", "CREATE TABLE `app`.`orders` (\n  `id` int NOT NULL\n)")));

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
            RenderedObject.of(ObjectKind.FUNCTION, "app", "add(integer)", "CREATE FUNCTION a"))))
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
        assertThat(RenderedFile.join(List.of())).isEmpty();
    }

    @Test
    void ordersByCodePointNotByUtf16Unit()
    {
        // U+FFFD sorts before U+1F600 by code point, but after its first UTF-16 unit (0xD83D) by String.compareTo.
        String replacement = "�";
        String emoji = "😀";
        assertThat(replacement.compareTo(emoji)).isPositive();

        assertThat(RenderedFile.sorted(List.of(RenderedObject.table("app", emoji, "CREATE TABLE b"), RenderedObject.table("app", replacement, "CREATE TABLE a"))))
            .extracting(RenderedObject::name)
            .containsExactly(replacement, emoji);
        assertThat(RenderedFile.compareCodePoints("ab", "abc")).isNegative();
        assertThat(RenderedFile.compareCodePoints("abc", "abc")).isZero();
    }

    @Test
    void failsOnAnObjectThatIsThereTwice()
    {
        assertThatThrownBy(() -> RenderedFile.join(List.of(RenderedObject.table("app", "orders", "CREATE TABLE a"), RenderedObject.table("app", "orders", "CREATE TABLE b"))))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The table app.orders is in the file twice");
    }

    @Test
    void aTableAndAViewMayShareANameAcrossKinds()
    {
        assertThat(RenderedFile.join(List.of(RenderedObject.table("app", "orders", "CREATE TABLE a"), RenderedObject.view("app", "orders", List.of(), "CREATE VIEW b"))))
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

}

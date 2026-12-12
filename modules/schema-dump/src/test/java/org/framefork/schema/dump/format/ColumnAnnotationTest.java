package org.framefork.schema.dump.format;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class ColumnAnnotationTest
{

    @Test
    void theMarkerIsTheSameForEveryDialect()
    {
        assertThat(ColumnAnnotation.MARKER).isEqualTo("-- @column ");
    }

    @Test
    void writesAndParsesALine()
    {
        String line = ColumnAnnotation.line("`id` bigint unsigned NOT NULL");

        assertThat(line).isEqualTo("-- @column `id` bigint unsigned NOT NULL");
        assertThat(ColumnAnnotation.isColumnLine(line)).isTrue();
        assertThat(ColumnAnnotation.payload(line)).isEqualTo("`id` bigint unsigned NOT NULL");
    }

    @Test
    void otherCommentsAreNoColumnAnnotations()
    {
        assertThat(ColumnAnnotation.isColumnLine("-- a comment")).isFalse();
        assertThat(ColumnAnnotation.isColumnLine("-- @columns `id` int")).isFalse();
        assertThat(ColumnAnnotation.isColumnLine("--@column `id` int")).isFalse();
        assertThat(ColumnAnnotation.isColumnLine("-- @column")).isFalse();
        assertThatThrownBy(() -> ColumnAnnotation.payload("-- a comment")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAPayloadOnMoreThanOneLine()
    {
        assertThatThrownBy(() -> ColumnAnnotation.line("`a` int\n`b` int")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void splitsColumnAnnotationsFromOtherComments()
    {
        ColumnAnnotation.Split split = ColumnAnnotation.split(List.of(
            "-- the totals per order",
            "-- @column `id` bigint NOT NULL",
            "-- @column `total` decimal(12,2) DEFAULT NULL",
            "-- maintained by hand"));

        assertThat(split.hasColumns()).isTrue();
        assertThat(split.payloads()).containsExactly("`id` bigint NOT NULL", "`total` decimal(12,2) DEFAULT NULL");
        assertThat(split.indexes()).containsExactly(1, 2);
        assertThat(split.otherComments()).containsExactly("-- the totals per order", "-- maintained by hand");
    }

    @Test
    void splitsCommentsWithoutColumnAnnotations()
    {
        ColumnAnnotation.Split split = ColumnAnnotation.split(List.of("-- just a comment"));

        assertThat(split.hasColumns()).isFalse();
        assertThat(split.otherComments()).containsExactly("-- just a comment");
    }
}

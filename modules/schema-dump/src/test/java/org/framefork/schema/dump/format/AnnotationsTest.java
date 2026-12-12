package org.framefork.schema.dump.format;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnnotationsTest
{

    @Test
    void aLineHasTheNameAndThePayload()
    {
        assertThat(Annotations.line(Annotations.NOT_GENERATED)).isEqualTo("-- @not-generated");
        assertThat(Annotations.line(Annotations.OVERLOAD, "2")).isEqualTo("-- @overload 2");
        assertThatThrownBy(() -> Annotations.line(Annotations.RETURNS, "a\nb")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aReaderFindsTheNameAndThePayloadOfALine()
    {
        assertThat(Annotations.isAnnotation("-- @references fk_ab ambiguous_ba")).isTrue();
        assertThat(Annotations.isAnnotation("-- a plain comment")).isFalse();
        assertThat(Annotations.name("-- @references fk_ab ambiguous_ba")).isEqualTo(Annotations.REFERENCES);
        assertThat(Annotations.payload("-- @references fk_ab ambiguous_ba")).isEqualTo("fk_ab ambiguous_ba");
        assertThat(Annotations.name("-- @table")).isEqualTo(Annotations.TABLE);
        assertThat(Annotations.payload("-- @table")).isEmpty();
        assertThatThrownBy(() -> Annotations.name("-- a plain comment")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void columnAnnotationsAreSeparatedFromOtherComments()
    {
        assertThat(ColumnAnnotation.MARKER).isEqualTo("-- @column ");
        assertThat(ColumnAnnotation.line("`id` int")).isEqualTo("-- @column `id` int");
        ColumnAnnotation.Split split = ColumnAnnotation.split(List.of("-- @not-generated", "-- @column a integer", "-- @column b text"));
        assertThat(split.payloads()).containsExactly("a integer", "b text");
        assertThat(split.indexes()).containsExactly(1, 2);
        assertThat(split.otherComments()).containsExactly("-- @not-generated");
        assertThatThrownBy(() -> ColumnAnnotation.payload("-- @table")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aReaderTellsAPlaceholderFromARealSelect()
    {
        String postgres = PostgresViewPlaceholder.select(List.of(new PostgresViewPlaceholder.Column("id", "integer"), new PostgresViewPlaceholder.Column("\"A b\"", "text")));
        assertThat(postgres).isEqualTo("/* body not dumped */\nSELECT\n  NULL::integer AS id,\n  NULL::text AS \"A b\"\nWHERE false");
        assertThat(PostgresViewPlaceholder.isPlaceholder(postgres)).isTrue();
        assertThat(PostgresViewPlaceholder.isPlaceholder(" SELECT 1")).isFalse();

        String mysql = MySqlViewPlaceholder.select(List.of("id", "a`b"));
        assertThat(mysql).isEqualTo("select NULL AS `id`, NULL AS `a``b` from DUAL where false");
        assertThat(MySqlViewPlaceholder.isPlaceholder(mysql, List.of("id", "a`b"))).isTrue();
        assertThat(MySqlViewPlaceholder.isPlaceholder(mysql, List.of("id"))).isFalse();
    }

    @Test
    void aReaderTellsARoutinePlaceholderAndFindsTheEndOfAParsedBody()
    {
        assertThat(PostgresRoutinePlaceholder.PLPGSQL).isEqualTo(" LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$");
        assertThat(PostgresRoutinePlaceholder.isPlaceholder(PostgresRoutinePlaceholder.INTERNAL)).isTrue();
        assertThat(PostgresRoutinePlaceholder.isPlaceholder(" LANGUAGE sql\nAS $function$SELECT 1$function$")).isFalse();
        assertThat(PostgresViewPlaceholder.MARKER).isEqualTo("/* body not dumped */");

        assertThat(PostgresBodyQuote.quote("BEGIN ATOMIC\n SELECT 1;\nEND")).isEqualTo("/*$body$*/\nBEGIN ATOMIC\n SELECT 1;\nEND\n/*$body$*/");
        assertThat(PostgresBodyQuote.quoteFor("SELECT '/*$body$*/ /*$body1$*/'")).isEqualTo("/*$body2$*/");
        assertThat(PostgresBodyQuote.isQuote("/*$body12$*/")).isTrue();
        assertThat(PostgresBodyQuote.isQuote("/*$bodyx$*/")).isFalse();
    }

    @Test
    void aReaderTellsAMySqlRoutinePlaceholderWhateverItsMessage()
    {
        assertThat(MySqlRoutinePlaceholder.FUNCTION).isEqualTo("    NO SQL\nRETURN (SELECT 1 UNION ALL SELECT 2)");
        assertThat(MySqlRoutinePlaceholder.procedure("body not dumped")).isEqualTo("SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'body not dumped'");
        assertThat(MySqlRoutinePlaceholder.procedure("it's a\\b\nc")).isEqualTo("SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'it''s a\\\\b\\nc'");

        assertThat(MySqlRoutinePlaceholder.isPlaceholder(MySqlRoutinePlaceholder.FUNCTION)).isTrue();
        assertThat(MySqlRoutinePlaceholder.isPlaceholder(MySqlRoutinePlaceholder.procedure("it's a\\b\nc"))).isTrue();
        assertThat(MySqlRoutinePlaceholder.isPlaceholder("SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'x'; SELECT 1")).isFalse();
        assertThat(MySqlRoutinePlaceholder.isPlaceholder("BEGIN\n  SIGNAL SQLSTATE '45000';\nEND")).isFalse();
    }
}

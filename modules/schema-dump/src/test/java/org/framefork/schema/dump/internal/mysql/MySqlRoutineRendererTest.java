package org.framefork.schema.dump.internal.mysql;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MySqlRoutineRendererTest
{

    @Test
    void theBodyOfAShowCreateStatementStartsBehindItsParameterListItsTypeAndItsComment()
    {
        assertThat(MySqlRoutineRenderer.body("CREATE DEFINER=`ro(ot`@`%` PROCEDURE `p`()\nSELECT 1", "")).isEqualTo("SELECT 1");
        assertThat(MySqlRoutineRenderer.body("""
            CREATE DEFINER=`root`@`%` FUNCTION `f`(x enum('a)','it\\'s',"b)") /* ) ' */, -- ) don't
              y int # ) don't
              , `z)` decimal(10,2)) RETURNS varchar(20) CHARSET latin1
                READS SQL DATA
                DETERMINISTIC
                SQL SECURITY INVOKER
                COMMENT 'it\\'s a \\\\ comment;\\nDEFINER'
            BEGIN
              RETURN 'COMMENT';
            END""", "STRICT_TRANS_TABLES")).isEqualTo("""
                READS SQL DATA
                DETERMINISTIC
                SQL SECURITY INVOKER
            BEGIN
              RETURN 'COMMENT';
            END""");
    }

    @Test
    void theParameterListIsReadInTheSqlModeOfTheRoutine()
    {
        assertThat(MySqlRoutineRenderer.body("CREATE DEFINER=\"root\"@\"%\" PROCEDURE \"p\"(\"x\\\" int, y enum('\\'))\nSELECT ')'", "ANSI_QUOTES,NO_BACKSLASH_ESCAPES")).isEqualTo("SELECT ')'");
        assertThat(MySqlRoutineRenderer.body("CREATE DEFINER=\"root\"@\"%\" PROCEDURE \"p\"(\"x\\\" int, y enum('\\')'))\nSELECT ')'", "ANSI_QUOTES")).isEqualTo("SELECT ')'");
        assertThat(MySqlRoutineRenderer.body("CREATE DEFINER=`root`@`%` PROCEDURE `p`(y enum(\"\\\")\"))\nSELECT ')'", "")).isEqualTo("SELECT ')'");
    }

    @Test
    void theLineEndsOfABodyDoNotDependOnWhoWroteIt()
    {
        assertThat(MySqlRoutineRenderer.body("CREATE DEFINER=`root`@`%` PROCEDURE `p`(a int,\r\nb int)\r\nBEGIN\r\nEND", "")).isEqualTo("BEGIN\nEND");
    }

    @Test
    void theDelimiterOfABlockIsInNoPartOfItsStatement()
    {
        assertThat(MySqlRoutineRenderer.block("BEGIN END")).isEqualTo("DELIMITER ;;\nBEGIN END\n;;\nDELIMITER ");
        assertThat(MySqlRoutineRenderer.block("SELECT ';;'")).isEqualTo("DELIMITER $$\nSELECT ';;'\n$$\nDELIMITER ");
        assertThat(MySqlRoutineRenderer.block("SELECT ';; $$ // $3$'")).isEqualTo("DELIMITER $4$\nSELECT ';; $$ // $3$'\n$4$\nDELIMITER ");
    }

    @Test
    void aBlockInItsSqlModeAndTimeZoneSetsTheSessionsBackAfterIt()
    {
        assertThat(MySqlRoutineRenderer.inSqlMode("DELIMITER ;;\nBEGIN END\n;;\nDELIMITER ", "ANSI_QUOTES", "+02:00")).isEqualTo("""
            SET @saved_sql_mode = @@SESSION.sql_mode;
            SET SESSION sql_mode = 'ANSI_QUOTES';
            SET @saved_time_zone = @@SESSION.time_zone;
            SET SESSION time_zone = '+02:00';
            DELIMITER ;;
            BEGIN END
            ;;
            DELIMITER ;
            SET SESSION sql_mode = @saved_sql_mode;
            SET SESSION time_zone = @saved_time_zone""");
        assertThat(MySqlRoutineRenderer.inSqlMode("SELECT 1", null, null)).isEqualTo("SELECT 1");
        assertThat(MySqlQuoting.quoteString("back\\slash's\nline", false)).isEqualTo("'back\\slash''s\nline'");
        assertThat(MySqlQuoting.forBackslashEscapes("`x'\\` enum('a\\\\b','c''d','e\\nf','g\\%') COMMENT 'h\\'i'", false))
            .isEqualTo("`x'\\` enum('a\\b','c''d','e\nf','g\\%') COMMENT 'h''i'");
        assertThat(MySqlQuoting.forBackslashEscapes("enum('a\\\\b')", true)).isEqualTo("enum('a\\\\b')");
    }
}

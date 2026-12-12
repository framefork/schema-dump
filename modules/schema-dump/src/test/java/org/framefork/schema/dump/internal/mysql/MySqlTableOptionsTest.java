package org.framefork.schema.dump.internal.mysql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MySqlTableOptionsTest
{

    /** The options that the reference strips with the table options. */
    private static final Set<String> STRIPPED_TABLE_OPTIONS = Set.of("ENGINE=", "DEFAULT CHARSET=", "COLLATE=", "ROW_FORMAT=");

    /**
     * Closing lines with version comments. The first two are what MySQL 8.4.10 prints for a table in a tablespace and for a partitioned table: the
     * {@code TABLESPACE} comment stands on the closing line, the {@code PARTITION BY} block on the lines below it, with {@code ENGINE = InnoDB} inside.
     */
    private static final List<String> STATEMENTS = List.of(
        """
            CREATE TABLE `app`.`ts` (
              `id` int NOT NULL AUTO_INCREMENT,
              PRIMARY KEY (`id`)
            ) /*!50100 TABLESPACE `innodb_system` */ ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci ROW_FORMAT=DYNAMIC COMMENT='x'""",
        """
            CREATE TABLE `app`.`p` (
              `id` int NOT NULL AUTO_INCREMENT,
              `d` date NOT NULL,
              PRIMARY KEY (`id`,`d`)
            ) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
            /*!50100 PARTITION BY RANGE (year(`d`))
            (PARTITION p0 VALUES LESS THAN (2000) ENGINE = InnoDB,
             PARTITION p1 VALUES LESS THAN MAXVALUE ENGINE = InnoDB) */""",
        """
            CREATE TABLE `app`.`e` (
              `id` int DEFAULT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf16 COLLATE=utf16_bin /*!80016 ENCRYPTION='N' */""",
        """
            CREATE TABLE `app`.`c` (
              `id` int DEFAULT NULL
            ) /*!50100 ENGINE=MyISAM ROW_FORMAT=FIXED */ /*!80016 ENCRYPTION='N' */ AUTO_INCREMENT=9 COMMENT='/*!50100 ENGINE=x */'""");

    @Test
    void strippingInsideVersionCommentsIsWhatItWasBeforeTheModel()
    {
        for (String statement : STATEMENTS) {
            assertThat(MySqlRenderer.withoutAutoIncrement(statement)).as(statement).isEqualTo(reference(statement, Set.of("AUTO_INCREMENT=")));
            assertThat(MySqlRenderer.stripTableOptions(statement)).as(statement).isEqualTo(reference(statement, STRIPPED_TABLE_OPTIONS));
        }
        assertThat(MySqlRenderer.stripTableOptions(STATEMENTS.get(0))).endsWith(") /*!50100 TABLESPACE `innodb_system` */ AUTO_INCREMENT=3 COMMENT='x'");
        assertThat(MySqlRenderer.stripTableOptions(STATEMENTS.get(3))).endsWith(") /*!50100 */ /*!80016 ENCRYPTION='N' */ AUTO_INCREMENT=9 COMMENT='/*!50100 ENGINE=x */'");
    }

    @Test
    void theListOfOptionsLeavesOutTheVersionComments()
    {
        assertThat(MySqlTableOptions.of(STATEMENTS.get(3))).extracting(option -> option.name() + "=" + option.value())
            .containsExactly("AUTO_INCREMENT=9", "COMMENT='/*!50100 ENGINE=x */'");
        assertThat(MySqlTableOptions.of(STATEMENTS.get(1))).extracting(option -> option.name() + "=" + option.value())
            .containsExactly("ENGINE=InnoDB", "AUTO_INCREMENT=5", "DEFAULT CHARSET=utf8mb4", "COLLATE=utf8mb4_0900_ai_ci");
    }

    /**
     * A copy of the stripping as the dumper did it before the model: {@code MySqlSchemaDumper.withoutTableOptions} and
     * {@code withoutTableOptionsOfClosingLine}.
     */
    private static String reference(String createTable, Set<String> options)
    {
        String[] lines = createTable.split("\n", -1);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].startsWith(")")) {
                lines[i] = referenceOfClosingLine(lines[i], options);
                break;
            }
        }
        return String.join("\n", lines);
    }

    private static String referenceOfClosingLine(String line, Set<String> options)
    {
        MySqlLexer lexer = new MySqlLexer(line);
        StringBuilder result = new StringBuilder();
        int copied = 0;
        while (!lexer.done()) {
            int start = lexer.position();
            String token = lexer.next();
            if (token.equalsIgnoreCase("DEFAULT") && lexer.peek().toUpperCase(Locale.ROOT).startsWith("CHARSET=")) {
                token = "DEFAULT " + lexer.next();
                if (MySqlTextTypes.affectsLength(token.substring("DEFAULT CHARSET=".length()))) {
                    continue;
                }
            }
            int equals = token.indexOf('=');
            if (equals < 0 || !options.contains(token.substring(0, equals + 1).toUpperCase(Locale.ROOT))) {
                continue;
            }
            if (equals == token.length() - 1) {
                lexer.next();
            }
            int from = start > 0 && line.charAt(start - 1) == ' ' ? start - 1 : start;
            result.append(line, copied, from);
            copied = lexer.offset();
        }
        return result.append(line, Math.min(copied, line.length()), line.length()).toString().stripTrailing();
    }
}

package org.framefork.schema.dump.internal.mysql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.Column;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DefinerMode;
import org.framefork.schema.dump.DependencyRenderMode;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Schema;
import org.framefork.schema.dump.SchemaModel;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.Table;
import org.framefork.schema.dump.View;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class MySqlRendererTest
{

    @Test
    void normalizingDropsTheAutoIncrementCounterAndTheDefiner()
    {
        assertThat(MySqlRenderer.withoutAutoIncrement("CREATE TABLE `t` (\n  `id` int NOT NULL AUTO_INCREMENT\n) ENGINE=InnoDB AUTO_INCREMENT=387 DEFAULT CHARSET=utf8mb4"))
            .isEqualTo("CREATE TABLE `t` (\n  `id` int NOT NULL AUTO_INCREMENT\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        assertThat(MySqlRenderer.withoutDefiner("CREATE ALGORITHM=UNDEFINED DEFINER=`app-definer`@`localhost` SQL SECURITY DEFINER VIEW `v` AS select 1 AS `a`"))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` AS select 1 AS `a`");
    }

    @Test
    void normalizingLeavesTextThatLooksLikeAnAutoIncrementCounter()
    {
        assertThat(MySqlRenderer.withoutAutoIncrement("CREATE TABLE `t` (\n  `id` int NOT NULL COMMENT 'x AUTO_INCREMENT=5'\n) ENGINE=InnoDB AUTO_INCREMENT=7 COMMENT='y AUTO_INCREMENT=6'"))
            .isEqualTo("CREATE TABLE `t` (\n  `id` int NOT NULL COMMENT 'x AUTO_INCREMENT=5'\n) ENGINE=InnoDB COMMENT='y AUTO_INCREMENT=6'");
        String view = "CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` AS select ' AUTO_INCREMENT=5' AS `a`";
        assertThat(MySqlRenderer.withoutDefiner(view)).isEqualTo(view);
    }

    @Test
    void normalizingDropsEveryFormOfADefinerButNoTextThatLooksLikeOne()
    {
        String expected = "CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW `v` AS select ' DEFINER=`a`@`b`' AS `a`";
        for (String definer : List.of("`we``ird`@`%`", "``@`localhost`", "`a`@``", "`a@b SQL SECURITY`@`10.0.0.%`", "`a VIEW `` x`@`%`")) {
            assertThat(MySqlRenderer.withoutDefiner(expected.replace("SQL SECURITY INVOKER", "DEFINER=" + definer + " SQL SECURITY INVOKER"))).as(definer).isEqualTo(expected);
        }
        String table = "CREATE TABLE `t` (\n  `id` int NOT NULL COMMENT 'x DEFINER=`a`@`b`'\n) ENGINE=InnoDB";
        assertThat(MySqlRenderer.withoutDefiner(table)).isEqualTo(table);
    }

    @Test
    void aViewTakesTheSchemaQualifiedSelectInformationSchemaStores()
    {
        assertThat(MySqlRenderer.withViewDefinition(
            "CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` AS select `s`.`id` AS `id` from `settings` `s`",
            "select `s`.`id` AS `id` from `app`.`settings` `s`"))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` AS select `s`.`id` AS `id` from `app`.`settings` `s`");
    }

    @Test
    void aViewKeepsItsColumnListWhateverItsColumnsAreNamed()
    {
        assertThat(MySqlRenderer.withViewDefinition(
            "CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `s`.`v` (`a AS b`,`c`) AS select `x`.`id` AS `id` from `x`",
            "select `x`.`id` AS `id` from `s`.`x`"))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `s`.`v` (`a AS b`,`c`) AS select `x`.`id` AS `id` from `s`.`x`");
    }

    @Test
    void theObjectNameGetsItsSchema()
    {
        assertThat(MySqlRenderer.qualify("CREATE TABLE `t` (\n  `t` int NOT NULL\n) ENGINE=InnoDB", name("app-main", "t"), false))
            .isEqualTo("CREATE TABLE `app-main`.`t` (\n  `t` int NOT NULL\n) ENGINE=InnoDB");
        assertThat(MySqlRenderer.qualify("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` AS select `x`.`v` AS `v` from `s`.`x`", name("s", "v"), true))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `s`.`v` AS select `x`.`v` AS `v` from `s`.`x`");
        assertThat(MySqlRenderer.qualify("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v` (`a`) AS select `x`.`v` AS `v` from `s`.`x`", name("s", "v"), true))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `s`.`v` (`a`) AS select `x`.`v` AS `v` from `s`.`x`");
        // SHOW CREATE VIEW qualifies the name of a view outside the connection's current database.
        assertThat(MySqlRenderer.qualify("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `s`.`v` AS select `x`.`v` AS `v` from `s`.`x`", name("s", "v"), true))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `s`.`v` AS select `x`.`v` AS `v` from `s`.`x`");
    }

    @Test
    void strippingTableOptionsLeavesTheColumnsTheCommentAndThePartitioning()
    {
        String createTable = """
            CREATE TABLE `app`.`orders` (
              `id` int NOT NULL,
              `name` varchar(10) COLLATE utf8mb4_bin NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci ROW_FORMAT=DYNAMIC STATS_PERSISTENT=0 COMMENT='ENGINE=MyISAM stays'
            /*!50100 PARTITION BY HASH (`id`)
            PARTITIONS 4 */""";

        assertThat(MySqlRenderer.stripTableOptions(createTable)).isEqualTo("""
            CREATE TABLE `app`.`orders` (
              `id` int NOT NULL,
              `name` varchar(10) COLLATE utf8mb4_bin NOT NULL
            ) STATS_PERSISTENT=0 COMMENT='ENGINE=MyISAM stays'
            /*!50100 PARTITION BY HASH (`id`)
            PARTITIONS 4 */""");
        assertThat(MySqlRenderer.stripTableOptions("CREATE TABLE `app`.`t` (\n  `id` int NOT NULL\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"))
            .isEqualTo("CREATE TABLE `app`.`t` (\n  `id` int NOT NULL\n)");
        // A quoted value before the options is not searched for them.
        assertThat(MySqlRenderer.stripTableOptions("CREATE TABLE `app`.`t` (\n  `id` int NOT NULL\n) CONNECTION='x ENGINE=y' ENGINE=FEDERATED COLLATE=utf8mb4_bin"))
            .isEqualTo("CREATE TABLE `app`.`t` (\n  `id` int NOT NULL\n) CONNECTION='x ENGINE=y'");
    }

    @Test
    void strippingTableOptionsKeepsACharacterSetThatTheLengthOfATextColumnDependsOn()
    {
        assertThat(MySqlRenderer.stripTableOptions("CREATE TABLE `app`.`t` (\n  `a` text\n) ENGINE=InnoDB DEFAULT CHARSET=utf16 COLLATE=utf16_bin"))
            .isEqualTo("CREATE TABLE `app`.`t` (\n  `a` text\n) DEFAULT CHARSET=utf16");
    }

    @Test
    void theTableOptionsAreFactsOfTheirOwn()
    {
        assertThat(MySqlTableOptions.of("CREATE TABLE `t` (\n  `id` int NOT NULL COMMENT 'x ENGINE=y'\n) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COMMENT='a=b'"))
            .containsExactly(new Table.Option("ENGINE", "InnoDB"), new Table.Option("AUTO_INCREMENT", "7"), new Table.Option("DEFAULT CHARSET", "utf8mb4"),
                new Table.Option("COMMENT", "'a=b'"));
        assertThat(MySqlTableOptions.of("CREATE TABLE `t` (\n  `id` int NOT NULL\n)")).isEmpty();
    }

    @Test
    void anOptionsListADirectoryAndAVersionCommentAreReadWhole()
    {
        String merge = "CREATE TABLE `t` (\n  `id` int NOT NULL\n) ENGINE=MRG_MyISAM DEFAULT CHARSET=utf8mb4 INSERT_METHOD=LAST UNION=(`a`,`b c`)";
        assertThat(MySqlTableOptions.of(merge)).containsExactly(new Table.Option("ENGINE", "MRG_MyISAM"), new Table.Option("DEFAULT CHARSET", "utf8mb4"),
            new Table.Option("INSERT_METHOD", "LAST"), new Table.Option("UNION", "(`a`,`b c`)"));
        assertThat(MySqlRenderer.stripTableOptions(merge)).isEqualTo("CREATE TABLE `t` (\n  `id` int NOT NULL\n) INSERT_METHOD=LAST UNION=(`a`,`b c`)");
        assertThat(MySqlRenderer.stripTableOptions("CREATE TABLE `t` (\n  `id` int NOT NULL\n) ENGINE=InnoDB STATS_SAMPLE_PAGES=8 COMMENT='x'", Set.of("STATS_SAMPLE_PAGES")))
            .isEqualTo("CREATE TABLE `t` (\n  `id` int NOT NULL\n) ENGINE=InnoDB COMMENT='x'");

        String directories = "CREATE TABLE `t` (\n  `id` int NOT NULL\n) ENGINE=InnoDB DATA DIRECTORY='/data/x' INDEX DIRECTORY='/index/x' /*!80016 ENCRYPTION='N' */";
        assertThat(MySqlTableOptions.of(directories)).containsExactly(new Table.Option("ENGINE", "InnoDB"), new Table.Option("DATA DIRECTORY", "'/data/x'"),
            new Table.Option("INDEX DIRECTORY", "'/index/x'"));
        assertThat(MySqlRenderer.stripTableOptions(directories)).isEqualTo("CREATE TABLE `t` (\n  `id` int NOT NULL\n) DATA DIRECTORY='/data/x' INDEX DIRECTORY='/index/x' /*!80016 ENCRYPTION='N' */");
        assertThat(MySqlRenderer.withoutAutoIncrement(directories.replace("ENGINE=InnoDB", "ENGINE=InnoDB AUTO_INCREMENT=3"))).isEqualTo(directories);
    }

    @Test
    void rendersAModelWithItsSignatures()
    {
        Table table = new Table(name("app", "orders"), Table.Type.ORDINARY, false, false, null, null, null, List.of(), List.of(), List.of(), List.of(), null, false, List.of(),
            "CREATE TABLE `orders` (\n  `id` int NOT NULL AUTO_INCREMENT\n) ENGINE=InnoDB AUTO_INCREMENT=5", 5L, List.of(new Table.Option("ENGINE", "InnoDB")), null, List.of(), null, false, false, List.of());
        View view = new View(name("app", "totals"), false, List.of(column("id", "int", "int", null, true, null), column("note", "text", "text", "utf16", false, "it's")), null,
            List.of(), null, false, List.of(), null, "root@%", List.of(), null, null);
        Routine function = new Routine(name("app", "twice"), Routine.Type.FUNCTION, List.of(parameter(Routine.Mode.IN, "x", type("varchar(10)", "varchar", "utf8mb4", "utf8mb4_bin"))),
            type("int", "int", null, null), false, null, null, 0, null, null, null, null, null, "doubles x", false, List.of(), "SQL", null, null, null);
        Routine procedure = new Routine(name("app", "reset"), Routine.Type.PROCEDURE, List.of(parameter(Routine.Mode.INOUT, "n", type("int", "int", null, null))), null, false, null,
            null, 0, null, null, null, null, null, null, false, List.of(), "SQL", null, null, null);
        SchemaModel model = new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(schema("app", "utf8mb4_0900_ai_ci"), view, procedure, function, table), null);

        assertThat(MySqlRenderer.render(model, RenderOptions.builder().views(CodeMode.SIGNATURES).routines(CodeMode.SIGNATURES).columnAnnotations(true).stripTableOptions(true)
            .sessionPreamble(false).databaseStatements(false).build()))
            .isEqualTo("""
                CREATE TABLE `app`.`orders` (
                  `id` int NOT NULL AUTO_INCREMENT
                );

                CREATE FUNCTION `app`.`twice`(
                  `x` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin
                ) RETURNS int
                    COMMENT 'doubles x'
                    NO SQL
                RETURN (SELECT 1 UNION ALL SELECT 2);

                CREATE PROCEDURE `app`.`reset`(
                  INOUT `n` int
                )
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'body not dumped';

                -- @column `id` int NOT NULL
                -- @column `note` text CHARACTER SET utf16 DEFAULT NULL COMMENT 'it''s'
                CREATE VIEW `app`.`totals` AS select NULL AS `id`, NULL AS `note` from DUAL where false;
                """);
    }

    @Test
    void theViewModeSignaturesNeedsTheColumnAnnotationsOfEveryView()
    {
        View view = new View(name("app", "totals"), false, List.of(column("id", "int", "int", null, true, null)), null, List.of(), null, false, List.of(), null, null, List.of(), null, null);
        SchemaModel model = new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(view), null);

        assertThatThrownBy(() -> MySqlRenderer.render(model, RenderOptions.builder().views(CodeMode.SIGNATURES).build()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The view mode signatures needs the column annotations of every MySQL view, which state its column types, and the options leave them out above"
                + " app.totals. Annotate every view, or use the view mode full or none");
        assertThat(MySqlRenderer.render(model, RenderOptions.builder().views(CodeMode.NONE).build())).isEmpty();
    }

    @Test
    void theModeFullNeedsTheDefinitionsThatTheUserMayNotSee()
    {
        View view = new View(name("app", "totals"), false, List.of(), null, List.of(), null, false, List.of(), null, null, List.of(), null, null);
        Routine procedure = new Routine(name("app", "reset"), Routine.Type.PROCEDURE, List.of(), null, false, null, null, 0, null, null, null, null, null, null, false, List.of(),
            "SQL", null, null, null);

        assertThatThrownBy(() -> MySqlRenderer.render(new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(view), null), RenderOptions.builder().views(CodeMode.FULL).build()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessageContaining("the definition of the view app.totals")
            .hasMessageContaining("SHOW VIEW");
        assertThatThrownBy(() -> MySqlRenderer.render(new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(procedure), null), RenderOptions.builder().routines(CodeMode.FULL).build()))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("MySQL does not show this user the body of app.reset, which the routine mode full dumps. Grant the user the SHOW_ROUTINE privilege, or use the mode signatures");
    }

    @Test
    void aViewInFullHasTheSelectOfInformationSchemaWithoutTheDefiner()
    {
        View view = new View(name("app", "totals"), false, List.of(column("id", "int", "int", null, true, null)), "select `app`.`t`.`id` AS `id` from `app`.`t`", List.of(), null,
            false, List.of(), "CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `totals` AS select `t`.`id` AS `id` from `t`", "root@%", List.of(), null, null);
        SchemaModel model = new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(view), null);

        assertThat(MySqlRenderer.render(model, RenderOptions.builder().definer(DefinerMode.STRIP).sessionPreamble(false).databaseStatements(false).build()))
            .isEqualTo("CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `app`.`totals` AS select `app`.`t`.`id` AS `id` from `app`.`t`;\n");
        assertThat(MySqlRenderer.render(model, RenderOptions.defaults())).isEqualTo("""
            SET NAMES utf8mb4;
            SET FOREIGN_KEY_CHECKS = 0;
            SET @session_sql_mode = @@SESSION.sql_mode;
            SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

            USE `app`;
            SET SESSION sql_mode = @session_sql_mode;
            CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`totals` AS select `app`.`t`.`id` AS `id` from `app`.`t`;
            SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

            SET FOREIGN_KEY_CHECKS = 1;
            SET SESSION sql_mode = @session_sql_mode;
            """);
    }

    @Test
    void theCounterAndTheMessageOfAPlaceholderAreOptions()
    {
        Table table = new Table(name("app", "orders"), Table.Type.ORDINARY, false, false, null, null, null, List.of(), List.of(), List.of(), List.of(), null, false, List.of(),
            "CREATE TABLE `orders` (\n  `id` int NOT NULL AUTO_INCREMENT\n) ENGINE=InnoDB AUTO_INCREMENT=5", 5L, List.of(new Table.Option("ENGINE", "InnoDB")), null, List.of(), null, false, false, List.of());
        Routine procedure = new Routine(name("app", "reset"), Routine.Type.PROCEDURE, List.of(), null, false, null, null, 0, null, null, null, null, null, null, false, List.of(),
            "SQL", null, null, null);
        SchemaModel model = new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(schema("app", "utf8mb4_0900_ai_ci"), table, procedure), null);

        assertThat(MySqlRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).build()))
            .contains(") ENGINE=InnoDB;", "SET MESSAGE_TEXT = 'body not dumped';");
        assertThat(MySqlRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).stripAutoIncrement(false).mysqlProcedurePlaceholderMessage("it's gone").build()))
            .contains(") ENGINE=InnoDB AUTO_INCREMENT=5;", "SET MESSAGE_TEXT = 'it''s gone';");
        assertThat(MySqlRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).dependencies(DependencyRenderMode.FAIL).build()))
            .isEqualTo(MySqlRenderer.render(model, RenderOptions.builder().routines(CodeMode.SIGNATURES).dependencies(DependencyRenderMode.RENDER).build()));
    }

    private static Schema schema(String name, String defaultCollation)
    {
        String quoted = MySqlQuoting.quoteIdentifier(name);
        return new Schema(new ObjectName(name, name, quoted, quoted), null, defaultCollation, false, List.of(), null, null);
    }

    private static DataType type(String sql, String name, @Nullable String characterSet, @Nullable String collation)
    {
        return new DataType(sql, new ObjectName("", name, "", name), false, null, characterSet, collation);
    }

    private static Column column(String name, String sql, String type, @Nullable String characterSet, boolean notNull, @Nullable String comment)
    {
        return new Column(new Identifier(name, MySqlQuoting.quoteIdentifier(name)), type(sql, type, characterSet, null), null, Column.Identity.NONE, Column.Generation.NONE, notNull,
            null, null, comment, null, true, null, false, false, null, false);
    }

    private static Routine.Parameter parameter(Routine.Mode mode, String name, DataType type)
    {
        return new Routine.Parameter(new Identifier(name, MySqlQuoting.quoteIdentifier(name)), mode, type, null);
    }

    private static ObjectName name(String schema, String name)
    {
        return new ObjectName(schema, name, MySqlQuoting.quoteIdentifier(schema), MySqlQuoting.quoteIdentifier(name));
    }
}

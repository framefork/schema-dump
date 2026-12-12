package org.framefork.schema.dump.mysql.testing;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.framefork.schema.dump.DumpMode;
import org.framefork.schema.dump.DumpOptions;
import org.framefork.schema.dump.mysql.MySqlSchemaDumper;
import org.junit.jupiter.api.Test;

/** The golden files of the newest MySQL 9 release, with the fixtures of what MySQL 9 has. */
class MySql9GoldenTest extends MySqlGoldenSuite
{

    @Override
    String image()
    {
        return "mysql:9.7.4";
    }

    @Override
    List<String> fixtureExtensions()
    {
        return List.of("mysql-9");
    }

    @Override
    List<String> extraFixtures()
    {
        return List.of("scripts");
    }

    @Override
    List<Case> cases()
    {
        List<Case> cases = new ArrayList<>(super.cases());
        cases.add(Case.of("scripts", "defaults", DumpOptions.builder().schemas("scripts")));
        return cases;
    }

    @Test
    void aJavaScriptRoutineCannotBeDumpedInFull() throws Exception
    {
        try (Connection connection = root()) {
            assertThatThrownBy(() -> new MySqlSchemaDumper().dump(connection, DumpOptions.builder().schemas("scripts").routines(DumpMode.FULL).build()))
                .isInstanceOf(SQLException.class)
                .hasMessage("The function scripts.twice is written in JAVASCRIPT. The routine mode full dumps only routines written in SQL: exclude it from the dump, or use the mode signatures");
        }
    }
}

package org.framefork.schema.dump.postgres.testing;

import java.util.List;
import java.util.stream.Stream;

/** The golden files of PostgreSQL 18, with the fixtures of what it added. */
class Postgres18GoldenTest extends PostgresGoldenSuite
{

    @Override
    String image()
    {
        return "postgres:18.7";
    }

    @Override
    List<String> fixtures()
    {
        return Stream.concat(super.fixtures().stream(), Stream.of("postgres-18")).toList();
    }
}

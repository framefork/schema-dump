package org.framefork.schema.dump.postgres.testing;

/** The golden files of PostgreSQL 17. */
class Postgres17GoldenTest extends PostgresGoldenSuite
{

    @Override
    String image()
    {
        return "postgres:17.12";
    }
}

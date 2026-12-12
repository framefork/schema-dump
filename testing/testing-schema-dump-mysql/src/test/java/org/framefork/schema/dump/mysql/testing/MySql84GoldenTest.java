package org.framefork.schema.dump.mysql.testing;

/** The golden files of MySQL 8.4 LTS. */
class MySql84GoldenTest extends MySqlGoldenSuite
{

    @Override
    String image()
    {
        return "mysql:8.4.10";
    }
}

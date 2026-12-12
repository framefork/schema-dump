package org.framefork.schema.dump.internal.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostgresRowsTest
{

    @Test
    void aBuiltInTypeIsTheOnePostgresPrintsWithTheDimensionsOfAnArray()
    {
        assertThat(PostgresRows.type("numeric(5,2)", null, 0)).isEqualTo("numeric(5,2)");
        assertThat(PostgresRows.type("character varying(5)[]", null, 1)).isEqualTo("character varying(5)[]");
        assertThat(PostgresRows.type("timestamp(2) without time zone[]", null, 3)).isEqualTo("timestamp(2) without time zone[][][]");
    }

    @Test
    void anyOtherTypeGetsItsSchema()
    {
        assertThat(PostgresRows.type("state", "app.state", 0)).isEqualTo("app.state");
        assertThat(PostgresRows.type("app.state[]", "app.state", 2)).isEqualTo("app.state[][]");
        assertThat(PostgresRows.type("geometry(Point,4326)", "extensions.geometry", 0)).isEqualTo("extensions.geometry(Point,4326)");
        assertThat(PostgresRows.type("geometry(Point,4326)[]", "extensions.geometry", 1)).isEqualTo("extensions.geometry(Point,4326)[]");
        assertThat(PostgresRows.type("\"My (Type)\"", "app.\"My (Type)\"", 0)).isEqualTo("app.\"My (Type)\"");
    }
}

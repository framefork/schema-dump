package org.framefork.schema.dump;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ObjectNameTest
{

    @Test
    void aNameIsQualifiedWithItsSchema()
    {
        ObjectName name = new ObjectName("app", "Orders", "app", "\"Orders\"");

        assertThat(name.sql()).isEqualTo("app.\"Orders\"");
        assertThat(name).hasToString("app.Orders");
        assertThat(name.is("app", "Orders")).isTrue();
    }

    @Test
    void aNameWithoutASchemaStandsAlone()
    {
        ObjectName bigint = new ObjectName("", "bigint", "", "bigint");

        assertThat(bigint.sql()).isEqualTo("bigint");
        assertThat(bigint).hasToString("bigint");
    }
}

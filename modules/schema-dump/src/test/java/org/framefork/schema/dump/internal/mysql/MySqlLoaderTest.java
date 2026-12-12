package org.framefork.schema.dump.internal.mysql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Table;
import org.junit.jupiter.api.Test;

class MySqlLoaderTest
{

    @Test
    void theDefaultSchemaIsTheConnectionsCurrentDatabase() throws SQLException
    {
        assertThat(MySqlLoader.defaultSchemas(connectionWithCatalog("app"))).containsExactly("app");
        assertThatThrownBy(() -> MySqlLoader.defaultSchemas(connectionWithCatalog(null)))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining("no current database");
    }

    @Test
    void aTableKeepsItsAutoIncrementCounterApartFromItsOtherOptionsAlsoBeyondTheRangeOfALong()
    {
        Table table = MySqlLoader.table(new ObjectName("app", "big", "`app`", "`big`"), "big ids", true,
            "CREATE TABLE `big` (\n  `id` bigint unsigned NOT NULL AUTO_INCREMENT,\n  PRIMARY KEY (`id`)\n) ENGINE=InnoDB AUTO_INCREMENT=18446744073709551001 COMMENT='big ids'");

        assertThat(table.autoIncrement()).isNotNull().satisfies(counter -> assertThat(Long.toUnsignedString(counter)).isEqualTo("18446744073709551001"));
        assertThat(table.options()).containsExactly(new Table.Option("ENGINE", "InnoDB"), new Table.Option("COMMENT", "'big ids'"));
        assertThat(table.type()).isEqualTo(Table.Type.PARTITIONED);
        assertThat(table.comment()).isEqualTo("big ids");
        assertThat(MySqlLoader.table(table.name(), null, false, "CREATE TABLE `big` (\n  `id` int NOT NULL\n) ENGINE=InnoDB").autoIncrement()).isNull();
    }

    private static Connection connectionWithCatalog(String catalog)
    {
        return (Connection) Proxy.newProxyInstance(MySqlLoaderTest.class.getClassLoader(), new Class<?>[] {Connection.class}, (proxy, method, args) -> {
            if (method.getName().equals("getCatalog")) {
                return catalog;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}

package org.framefork.schema.dump;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLFeatureNotSupportedException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaRendererTest
{

    @TempDir
    Path tempDir;

    private final SchemaModel model = new SchemaModel(Dialect.POSTGRESQL, List.of("app"), List.of(new Schema(new ObjectName("app", "app", "app", "app"), "the app", null, false, List.of(), null, null)), null);

    @Test
    void writesTheFileCreatingItsDirectories() throws Exception
    {
        Path file = tempDir.resolve("src/main/sql/schema.sql");

        SchemaRenderer.render(model, RenderOptions.defaults(), file);

        assertThat(file).content().isEqualTo("""
            SET check_function_bodies = off;
            SET client_min_messages = warning;

            CREATE SCHEMA IF NOT EXISTS app;
            COMMENT ON SCHEMA app IS 'the app';
            """);
        assertThat(tempDir.resolve("src/main/sql/.schema.sql.partial")).doesNotExist();
    }

    @Test
    void aFailedRenderLeavesTheExistingFileAsItWas() throws Exception
    {
        Path file = tempDir.resolve("schema.sql");
        Files.writeString(file, "committed");
        View view = new View(new ObjectName("app", "v", "`app`", "`v`"), false, List.of(), null, List.of(), null, false, List.of(), null, null, List.of(), null, null);
        SchemaModel unreadable = new SchemaModel(Dialect.MYSQL, List.of("app"), List.of(view), null);

        assertThatThrownBy(() -> SchemaRenderer.render(unreadable, RenderOptions.defaults(), file)).isInstanceOf(SchemaRenderException.class).hasMessageContaining("SHOW VIEW");

        assertThat(file).hasContent("committed");
        try (var files = Files.list(tempDir)) {
            assertThat(files).containsExactly(file);
        }
    }

    @Test
    void theLoaderPicksTheDialectByTheProductName()
    {
        DatabaseMetaData metaData = (DatabaseMetaData) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
            (proxy, method, arguments) -> method.getName().equals("getDatabaseProductName") ? "Oracle" : null);
        Connection connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Connection.class},
            (proxy, method, arguments) -> method.getName().equals("getMetaData") ? metaData : null);

        assertThatThrownBy(() -> SchemaLoader.load(connection, LoadOptions.defaults())).isInstanceOf(SQLFeatureNotSupportedException.class)
            .hasMessage("The loader reads MySQL and PostgreSQL, not Oracle");
    }
}

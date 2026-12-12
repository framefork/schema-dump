package org.framefork.schema.dump;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import org.framefork.schema.dump.internal.postgres.PostgresLoader;

/**
 * Reads the schema of a live database into a {@link SchemaModel}, through JDBC only: the caller brings the connection and its driver. The dialect comes from
 * {@link java.sql.DatabaseMetaData#getDatabaseProductName()}.
 */
public final class SchemaLoader
{

    private SchemaLoader()
    {
    }

    /**
     * The objects that the options select, and the ones those need, marked as {@link DatabaseObject#dependency()}.
     *
     * @throws SQLFeatureNotSupportedException for a database other than PostgreSQL
     */
    public static SchemaModel load(Connection connection, LoadOptions options) throws SQLException
    {
        String product = connection.getMetaData().getDatabaseProductName();
        if (product.equals("PostgreSQL")) {
            return PostgresLoader.load(connection, options);
        }
        throw new SQLFeatureNotSupportedException("The loader reads PostgreSQL only, not " + product + "; dump MySQL with MySqlSchemaDumper");
    }
}

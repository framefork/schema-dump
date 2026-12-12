package org.framefork.schema.dump.internal.postgres;

import java.util.Optional;

/**
 * The sequence that a column's default names by the name PostgreSQL gives the sequence of a serial column, {@code <table>_<column>_seq}, also when the
 * table was renamed later, or when PostgreSQL quotes the name in the default.
 */
final class SerialSequence
{

    private SerialSequence()
    {
    }

    /** @param defaultValue the column's default as PostgreSQL prints it */
    static Optional<PostgresName> namedBy(PostgresName table, String column, String defaultValue)
    {
        String sequence = table.name() + "_" + column + "_seq";
        boolean named = defaultValue.equals("nextval('" + sequence + "'::regclass)") || defaultValue.equals("nextval('" + table.schema() + "." + sequence + "'::regclass)");
        return named ? Optional.of(new PostgresName(table.schema(), sequence)) : Optional.empty();
    }
}

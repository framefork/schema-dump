package org.framefork.schema.dump.internal;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The check that every schema the load options name is there. A misspelled schema, or one the user may not see, would otherwise load as an empty model
 * that renders an empty file. The schemas a loader takes by default, when the options name none, are not checked.
 */
public final class MissingSchemas
{

    private MissingSchemas()
    {
    }

    /**
     * @param requested the schemas the load options name
     * @param found those of them that the database shows the user
     * @throws SQLException naming every requested schema that the database does not show, in the order of the options
     */
    public static void failOnMissing(List<String> requested, Set<String> found) throws SQLException
    {
        Set<String> missing = new LinkedHashSet<>(requested);
        missing.removeAll(found);
        if (missing.isEmpty()) {
            return;
        }
        String names = missing.stream().map(schema -> "'" + schema + "'").collect(Collectors.joining(", "));
        throw new SQLException(missing.size() == 1
            ? "Cannot load the schema " + names + ": it does not exist, or this user cannot see it"
            : "Cannot load the schemas " + names + ": each does not exist, or this user cannot see it");
    }
}

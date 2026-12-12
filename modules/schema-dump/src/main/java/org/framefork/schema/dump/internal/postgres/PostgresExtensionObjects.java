package org.framefork.schema.dump.internal.postgres;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The objects that extensions own, which the loader leaves out unless {@link org.framefork.schema.dump.LoadOptions#extensionObjects()} is on. By their OIDs,
 * since a user's routine can have the name of an extension's.
 */
record PostgresExtensionObjects(Set<Long> relations, Set<Long> types, Set<Long> routines)
{

    /** The relations, types and routines that an extension owns, with the kind of each. */
    private static final String OWNED = """
        SELECT objid, CASE classid WHEN 'pg_class'::regclass THEN 'relation' WHEN 'pg_type'::regclass THEN 'type' ELSE 'routine' END AS kind
        FROM pg_depend
        WHERE deptype = 'e' AND classid IN ('pg_class'::regclass, 'pg_type'::regclass, 'pg_proc'::regclass)
        """;

    /** @param included whether the loader reads what extensions own, so it leaves out nothing */
    static PostgresExtensionObjects leftOut(PostgresCatalog catalog, boolean included) throws SQLException
    {
        List<Owned> owned = included ? List.of() : catalog.all(OWNED, row -> new Owned(row.getString("kind"), row.getLong("objid")));
        return new PostgresExtensionObjects(oids(owned, "relation"), oids(owned, "type"), oids(owned, "routine"));
    }

    private record Owned(String kind, long oid)
    {
    }

    private static Set<Long> oids(List<Owned> owned, String kind)
    {
        return owned.stream().filter(object -> object.kind().equals(kind)).map(Owned::oid).collect(Collectors.toSet());
    }
}

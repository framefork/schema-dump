package org.framefork.schema.dump.internal.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.framefork.schema.dump.CatalogOption;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.Extension;
import org.framefork.schema.dump.ForeignDataWrapper;
import org.framefork.schema.dump.ForeignServer;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;

/** The extensions, foreign-data wrappers and foreign servers' part of {@link PostgresLoader}. */
final class PostgresForeignLoader
{

    /** The extensions of the schemas, but {@code plpgsql}, which every database has. */
    private static final String EXTENSIONS = """
        SELECT n.nspname AS object_schema, e.extname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(e.extname) AS object_quoted_name,
            e.extversion, obj_description(e.oid, 'pg_extension') AS comment
        FROM pg_extension e
        JOIN pg_namespace n ON n.oid = e.extnamespace
        WHERE n.nspname = ANY (?) AND e.extname <> 'plpgsql'
        ORDER BY n.nspname, e.extname
        """;

    /** The {@code name=value} options of the column {@code options}, as the arrays {@code option_names} and {@code option_values}, in their order. */
    private static final String OPTIONS = """
            ARRAY(SELECT o.option_name FROM pg_options_to_table(%1$s) WITH ORDINALITY AS o (option_name, option_value, position) ORDER BY o.position) AS option_names,
            ARRAY(SELECT o.option_value FROM pg_options_to_table(%1$s) WITH ORDINALITY AS o (option_name, option_value, position) ORDER BY o.position) AS option_values""";

    /** The servers of the names that no extension owns. */
    private static final String SERVERS = """
        SELECT '' AS object_schema, s.srvname AS object_name, '' AS object_quoted_schema, quote_ident(s.srvname) AS object_quoted_name,
            w.fdwname AS wrapper, quote_ident(w.fdwname) AS wrapper_quoted, s.srvtype, s.srvversion, obj_description(s.oid, 'pg_foreign_server') AS comment,
            %s
        FROM pg_foreign_server s
        JOIN pg_foreign_data_wrapper w ON w.oid = s.srvfdw
        WHERE s.srvname = ANY (?)
            AND NOT EXISTS (SELECT FROM pg_depend d WHERE d.classid = 'pg_foreign_server'::regclass AND d.objid = s.oid AND d.deptype = 'e')
        ORDER BY s.srvname
        """.formatted(OPTIONS.formatted("s.srvoptions"));

    /** The foreign-data wrappers of the names that no extension owns. */
    private static final String WRAPPERS = """
        SELECT '' AS object_schema, w.fdwname AS object_name, '' AS object_quoted_schema, quote_ident(w.fdwname) AS object_quoted_name,
            hn.nspname AS handler_schema, h.proname AS handler_name, quote_ident(hn.nspname) AS handler_quoted_schema, quote_ident(h.proname) AS handler_quoted_name,
            vn.nspname AS validator_schema, v.proname AS validator_name, quote_ident(vn.nspname) AS validator_quoted_schema, quote_ident(v.proname) AS validator_quoted_name,
            obj_description(w.oid, 'pg_foreign_data_wrapper') AS comment,
            %s
        FROM pg_foreign_data_wrapper w
        LEFT JOIN pg_proc h ON h.oid = w.fdwhandler
        LEFT JOIN pg_namespace hn ON hn.oid = h.pronamespace
        LEFT JOIN pg_proc v ON v.oid = w.fdwvalidator
        LEFT JOIN pg_namespace vn ON vn.oid = v.pronamespace
        WHERE w.fdwname = ANY (?)
            AND NOT EXISTS (SELECT FROM pg_depend d WHERE d.classid = 'pg_foreign_data_wrapper'::regclass AND d.objid = w.oid AND d.deptype = 'e')
        ORDER BY w.fdwname
        """.formatted(OPTIONS.formatted("w.fdwoptions"));

    private PostgresForeignLoader()
    {
    }

    /** The extensions of the schemas that the options select. */
    static List<Extension> extensions(PostgresCatalog catalog, List<String> schemas, LoadOptions options) throws SQLException
    {
        if (!options.kinds().contains(ObjectKind.EXTENSION)) {
            return List.of();
        }
        return catalog.inSchemas(EXTENSIONS, schemas, row -> new Extension(PostgresRows.objectName(row, "object"), row.getString("extversion"), row.getString("comment"), false,
            List.of())).stream().filter(extension -> options.selects(extension.name().schema(), extension.name().name())).toList();
    }

    /** The extensions of the names, of any schema. */
    private static final String EXTENSIONS_BY_NAME = """
        SELECT n.nspname AS object_schema, e.extname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(e.extname) AS object_quoted_name,
            e.extversion, obj_description(e.oid, 'pg_extension') AS comment
        FROM pg_extension e
        JOIN pg_namespace n ON n.oid = e.extnamespace
        WHERE e.extname = ANY (?)
        ORDER BY e.extname
        """;

    /**
     * The extensions that the objects need, along {@link Reference.Reason#EXTENSION_MEMBER} edges, and that are not among them, as dependencies: their
     * schemas are not loaded ones.
     */
    static List<Extension> dependencyExtensions(PostgresCatalog catalog, List<DatabaseObject> objects) throws SQLException
    {
        Set<ObjectName> loaded = objects.stream().filter(Extension.class::isInstance).map(DatabaseObject::name).collect(Collectors.toSet());
        List<String> needed = objects.stream().flatMap(object -> object.dependsOn().stream())
            .filter(reference -> reference.reason() == Reference.Reason.EXTENSION_MEMBER && reference.kind() == ObjectKind.EXTENSION && !loaded.contains(reference.name()))
            .map(reference -> reference.name().name()).distinct().sorted().toList();
        if (needed.isEmpty()) {
            return List.of();
        }
        return catalog.inSchemas(EXTENSIONS_BY_NAME, needed, row -> new Extension(PostgresRows.objectName(row, "object"), row.getString("extversion"), row.getString("comment"),
            true, List.of()));
    }

    /**
     * The foreign servers that the foreign tables use, and the foreign-data wrappers that those servers use, of the kinds that the options select. An
     * extension's server or wrapper is left out: the extension creates it.
     */
    static List<DatabaseObject> serversAndWrappers(PostgresCatalog catalog, Collection<Identifier> servers, Set<ObjectKind> kinds) throws SQLException
    {
        if (servers.isEmpty() || !(kinds.contains(ObjectKind.FOREIGN_SERVER) || kinds.contains(ObjectKind.FOREIGN_DATA_WRAPPER))) {
            return List.of();
        }
        List<ForeignServer> loadedServers = catalog.inSchemas(SERVERS, servers.stream().map(Identifier::name).distinct().toList(), row -> new ForeignServer(
            PostgresRows.objectName(row, "object"), Objects.requireNonNull(PostgresRows.identifier(row, "wrapper")), row.getString("srvtype"), row.getString("srvversion"),
            options(row), row.getString("comment"), false, List.of(), null));
        List<DatabaseObject> result = new ArrayList<>();
        if (kinds.contains(ObjectKind.FOREIGN_DATA_WRAPPER)) {
            List<String> wrappers = loadedServers.stream().map(server -> server.wrapper().name()).distinct().toList();
            if (!wrappers.isEmpty()) {
                result.addAll(catalog.inSchemas(WRAPPERS, wrappers, row -> new ForeignDataWrapper(PostgresRows.objectName(row, "object"),
                    PostgresRows.nullableObjectName(row, "handler"), PostgresRows.nullableObjectName(row, "validator"), options(row), row.getString("comment"), false,
                    List.of(), null)));
            }
        }
        if (kinds.contains(ObjectKind.FOREIGN_SERVER)) {
            result.addAll(loadedServers);
        }
        return result;
    }

    private static List<CatalogOption> options(ResultSet row) throws SQLException
    {
        Object[] names = (Object[]) row.getArray("option_names").getArray();
        Object[] values = (Object[]) row.getArray("option_values").getArray();
        List<CatalogOption> result = new ArrayList<>(names.length);
        for (int i = 0; i < names.length; i++) {
            result.add(new CatalogOption(String.valueOf(names[i]), String.valueOf(values[i])));
        }
        return result;
    }
}

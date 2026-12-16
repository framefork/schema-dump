package org.framefork.schema.dump.internal.postgres;

import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.Trigger;

/** The triggers and rules' part of {@link PostgresLoader}. */
final class PostgresTriggerLoader
{

    /**
     * Without the triggers that the database makes, such as the ones of foreign keys. Of the triggers that a partition gets from its partitioned table, the
     * ones that fire otherwise than the trigger at the top of their partitions, which the {@code root} columns name.
     */
    private static final String TRIGGERS = """
        WITH RECURSIVE roots AS (
            SELECT oid, oid AS root
            FROM pg_trigger
            WHERE tgparentid = 0
            UNION ALL
            SELECT t.oid, r.root
            FROM pg_trigger t
            JOIN roots r ON t.tgparentid = r.oid
        )
        SELECT t.tgrelid, n.nspname AS object_schema, t.tgname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(t.tgname) AS object_quoted_name,
            n.nspname AS table_schema, c.relname AS table_name, quote_ident(n.nspname) AS table_quoted_schema, quote_ident(c.relname) AS table_quoted_name,
            pg_get_triggerdef(t.oid) AS definition, t.tgenabled AS state, t.tgconstraint <> 0 AS is_constraint, obj_description(t.oid, 'pg_trigger') AS comment,
            CASE WHEN t.tgparentid <> 0 THEN rn.nspname END AS root_schema, CASE WHEN t.tgparentid <> 0 THEN rc.relname END AS root_name,
            CASE WHEN t.tgparentid <> 0 THEN quote_ident(rn.nspname) END AS root_quoted_schema, CASE WHEN t.tgparentid <> 0 THEN quote_ident(rc.relname) END AS root_quoted_name
        FROM pg_trigger t
        JOIN pg_class c ON c.oid = t.tgrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        JOIN roots ON roots.oid = t.oid
        JOIN pg_trigger root ON root.oid = roots.root
        JOIN pg_class rc ON rc.oid = root.tgrelid
        JOIN pg_namespace rn ON rn.oid = rc.relnamespace
        WHERE t.tgrelid = ANY (?) AND NOT t.tgisinternal AND (t.tgparentid = 0 OR t.tgenabled <> root.tgenabled)
        ORDER BY t.tgrelid, t.tgname
        """;

    /** Without the {@code _RETURN} rules of views. */
    private static final String RULES = """
        SELECT r.ev_class, n.nspname AS object_schema, r.rulename AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(r.rulename) AS object_quoted_name,
            n.nspname AS table_schema, c.relname AS table_name, quote_ident(n.nspname) AS table_quoted_schema, quote_ident(c.relname) AS table_quoted_name,
            pg_get_ruledef(r.oid) AS definition, r.ev_enabled AS state, obj_description(r.oid, 'pg_rewrite') AS comment
        FROM pg_rewrite r
        JOIN pg_class c ON c.oid = r.ev_class
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE r.ev_class = ANY (?) AND r.rulename <> '_RETURN'
        ORDER BY r.ev_class, r.rulename
        """;

    private PostgresTriggerLoader()
    {
    }

    /** The triggers of the tables and views. */
    static List<Trigger> triggers(PostgresCatalog catalog, Collection<Long> relations) throws SQLException
    {
        Map<Long, List<Trigger>> triggers = catalog.byOid(TRIGGERS, relations, row -> new Trigger(PostgresRows.objectName(row, "object"), PostgresRows.objectName(row, "table"),
            row.getString("definition"), state(row.getString("state")), row.getBoolean("is_constraint"), row.getString("comment"), false, List.of(),
            PostgresRows.nullableObjectName(row, "root"), null, null, null));
        return relations.stream().flatMap(oid -> triggers.getOrDefault(oid, List.of()).stream()).toList();
    }

    /** The rules of the tables and views. */
    static List<Rule> rules(PostgresCatalog catalog, Collection<Long> relations) throws SQLException
    {
        Map<Long, List<Rule>> rules = catalog.byOid(RULES, relations, row -> {
            String definition = row.getString("definition");
            return new Rule(PostgresRows.objectName(row, "object"), PostgresRows.objectName(row, "table"),
                definition.endsWith(";") ? definition.substring(0, definition.length() - 1) : definition, state(row.getString("state")), row.getString("comment"), false,
                List.of());
        });
        return relations.stream().flatMap(oid -> rules.getOrDefault(oid, List.of()).stream()).toList();
    }

    /** @param state the letter of {@code pg_trigger.tgenabled} or {@code pg_rewrite.ev_enabled} */
    private static Trigger.FiringState state(String state)
    {
        return switch (state) {
            case "D" -> Trigger.FiringState.DISABLED;
            case "R" -> Trigger.FiringState.REPLICA;
            case "A" -> Trigger.FiringState.ALWAYS;
            default -> Trigger.FiringState.ENABLED;
        };
    }
}

package org.framefork.schema.dump.internal.mysql;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The global and schema privileges that MySQL's {@code SHOW GRANTS} lists for the current user, with the privileges of the roles that are active in the
 * session, and the partial revokes, which {@code SHOW GRANTS} lists as {@code REVOKE … ON `schema`.*} when {@code partial_revokes} is on. Table, column,
 * routine and proxy grants are ignored. Where the lines leave a doubt, the answer is no: a {@code REVOKE} line that does not parse keeps every grant from
 * confirming a schema, as a partial revoke would; a schema grant line that does not parse keeps every schema grant from confirming one; and among the
 * pattern grants that match a schema, all of them must carry the privilege, where MySQL would use the first one in its own order. So the result can miss
 * a privilege, never invent one.
 */
final class MySqlGrants
{

    /** A schema name in backticks, as MySQL prints it by default, in double quotes, under {@code ANSI_QUOTES}, or bare, under {@code sql_quote_show_create = 0}. */
    private static final String SCHEMA = "`((?:[^`]|``)+)`|\"((?:[^\"]|\"\")+)\"|([^\\s.`\"*]+)";

    private static final Pattern STATEMENT = Pattern.compile("^(GRANT|REVOKE) (.+?) ON (\\*\\.\\*|(?:" + SCHEMA + ")\\.\\*) (?:TO|FROM) .*$", Pattern.DOTALL);

    /** A grant on a schema or a pattern of schemas, which {@link #STATEMENT} reads unless the name is quoted in an unexpected way. */
    private static final Pattern SCHEMA_GRANT = Pattern.compile("^GRANT .+ ON .+\\.\\* TO .*$", Pattern.DOTALL);

    private static final String ALL = "ALL PRIVILEGES";

    private final Set<String> global;

    /** Privileges by the schema pattern of their grant, as {@code GRANT} reads it, see {@link #matches(String, String, boolean)}. */
    private final Map<String, Set<String>> schemas;

    /** The global privileges that a partial revoke takes away from a schema, by the schema's name. */
    private final Map<String, Set<String>> revoked;

    /** Whether {@code partial_revokes} is on, under which MySQL reads a schema grant's name as it is, without wildcards or escapes. */
    private final boolean partialRevokes;

    /** Whether a {@code REVOKE} line did not parse, so that a partial revoke may be unknown. */
    private final boolean unreadRevoke;

    /** Whether a schema grant line did not parse, so that the grant that MySQL uses for a schema may be unknown. */
    private final boolean unreadSchemaGrant;

    private MySqlGrants(Set<String> global, Map<String, Set<String>> schemas, Map<String, Set<String>> revoked, boolean partialRevokes, boolean unreadRevoke,
        boolean unreadSchemaGrant)
    {
        this.global = global;
        this.schemas = schemas;
        this.revoked = revoked;
        this.partialRevokes = partialRevokes;
        this.unreadRevoke = unreadRevoke;
        this.unreadSchemaGrant = unreadSchemaGrant;
    }

    /**
     * @param statements the rows of {@code SHOW GRANTS}
     * @param partialRevokes the value of {@code partial_revokes}
     */
    static MySqlGrants parse(List<String> statements, boolean partialRevokes)
    {
        Set<String> global = new HashSet<>();
        Map<String, Set<String>> schemas = new HashMap<>();
        Map<String, Set<String>> revoked = new HashMap<>();
        boolean unreadRevoke = false;
        boolean unreadSchemaGrant = false;
        for (String line : statements) {
            String statement = line.strip();
            Matcher matcher = STATEMENT.matcher(statement);
            if (!matcher.matches()) {
                unreadRevoke |= statement.startsWith("REVOKE ");
                unreadSchemaGrant |= SCHEMA_GRANT.matcher(statement).matches();
                continue;
            }
            Set<String> privileges = privileges(matcher.group(2));
            String schema = schemaName(matcher);
            if (schema == null) {
                // A partial revoke is always on a schema; a revoke on everything is no grant to begin with.
                if (matcher.group(1).equals("GRANT")) {
                    global.addAll(privileges);
                }
                continue;
            }
            (matcher.group(1).equals("GRANT") ? schemas : revoked).computeIfAbsent(schema, key -> new HashSet<>()).addAll(privileges);
        }
        return new MySqlGrants(global, schemas, revoked, partialRevokes, unreadRevoke, unreadSchemaGrant);
    }

    private static String schemaName(Matcher matcher)
    {
        if (matcher.group(4) != null) {
            return matcher.group(4).replace("``", "`");
        }
        if (matcher.group(5) != null) {
            return matcher.group(5).replace("\"\"", "\"");
        }
        return matcher.group(6);
    }

    private static Set<String> privileges(String list)
    {
        Set<String> privileges = new HashSet<>();
        for (String privilege : list.split(",")) {
            String name = privilege.strip().toUpperCase(Locale.ROOT);
            privileges.add(name.equals("ALL") ? ALL : name);
        }
        return privileges;
    }

    /** Whether the user has the privilege globally. A partial revoke can still take it away from some schemas. */
    boolean hasGlobal(String privilege)
    {
        return covers(global, privilege);
    }

    /**
     * Whether the user has the global privilege on the schema: it has it globally, no partial revoke takes it away from the schema, and no {@code REVOKE}
     * line was left unread. Unlike {@link #hasOn(String, String)}, a grant on the schema does not count, for a privilege that shows more globally than on
     * the schema, such as {@code SELECT} for routines.
     */
    boolean hasGlobalOn(String privilege, String schema)
    {
        return !unreadRevoke && !covers(revoked.getOrDefault(schema, Set.of()), privilege) && hasGlobal(privilege);
    }

    /** Whether the user has the global privilege on every schema: it has it globally, no partial revoke takes it away from any, and no {@code REVOKE} line was left unread. */
    boolean hasGlobalEverywhere(String privilege)
    {
        return !unreadRevoke && revoked.values().stream().noneMatch(privileges -> covers(privileges, privilege)) && hasGlobal(privilege);
    }

    /**
     * Whether the user has the privilege on the schema. A partial revoke takes it away whatever else grants it. When another role's grant on the schema
     * lifts the revoke, {@code SHOW GRANTS} lists no revoke; when it lists both lines, which happens for a schema name with {@code _}, MySQL hides the
     * schema's objects. Else the global privilege gives it, and else the schema grants: an exact one that matches alone counts, and without one, every
     * pattern grant that matches must carry the privilege. A grant is exact when MySQL reads its name as it is, under {@code partial_revokes}, or when the
     * name has no {@code _}, {@code %} or {@code \}. An escaped name such as {@code my\_db} is a pattern here: MySQL lets it decide alone only for a user
     * without an active role, and with any active role it may use another matching pattern first.
     */
    boolean hasOn(String privilege, String schema)
    {
        if (unreadRevoke || covers(revoked.getOrDefault(schema, Set.of()), privilege)) {
            return false;
        }
        if (hasGlobal(privilege)) {
            return true;
        }
        if (unreadSchemaGrant) {
            return false;
        }
        List<Set<String>> exact = new ArrayList<>();
        List<Set<String>> wildcard = new ArrayList<>();
        for (Map.Entry<String, Set<String>> grant : schemas.entrySet()) {
            if (matches(grant.getKey(), schema, !partialRevokes)) {
                (partialRevokes || isPlainName(grant.getKey()) ? exact : wildcard).add(grant.getValue());
            }
        }
        List<Set<String>> counted = exact.isEmpty() ? wildcard : exact;
        return !counted.isEmpty() && counted.stream().allMatch(privileges -> covers(privileges, privilege));
    }

    private static boolean covers(Set<String> privileges, String privilege)
    {
        return privileges.contains(privilege) || privileges.contains(ALL);
    }

    /** Whether the pattern has none of {@code _}, {@code %} and {@code \}, so that it is the name, character for character. */
    private static boolean isPlainName(String pattern)
    {
        return pattern.chars().noneMatch(c -> c == '_' || c == '%' || c == '\\');
    }

    /**
     * Whether the schema pattern of a grant matches the name.
     *
     * @param wildcards whether {@code _} and {@code %} are wildcards and {@code \} escapes the next character; else the pattern is the name, character for
     * character, as MySQL reads it under {@code partial_revokes}
     */
    static boolean matches(String pattern, String schema, boolean wildcards)
    {
        if (!wildcards) {
            return pattern.equals(schema);
        }
        StringBuilder regex = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\\' && i + 1 < pattern.length()) {
                literal.append(pattern.charAt(++i));
            } else if (c == '_' || c == '%') {
                regex.append(Pattern.quote(literal.toString())).append(c == '_' ? "." : ".*");
                literal.setLength(0);
            } else {
                literal.append(c);
            }
        }
        regex.append(Pattern.quote(literal.toString()));
        return Pattern.compile(regex.toString(), Pattern.DOTALL).matcher(schema).matches();
    }
}

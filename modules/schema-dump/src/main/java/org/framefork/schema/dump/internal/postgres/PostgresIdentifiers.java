package org.framefork.schema.dump.internal.postgres;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** PostgreSQL's quoting of identifiers, without a connection: {@code quote_ident} and the parse of a list of names, such as a {@code search_path}. */
final class PostgresIdentifiers
{

    /**
     * The keywords that {@code quote_ident} quotes: every one that is not unreserved, in the categories reserved, column name and type or function name of
     * {@code pg_get_keywords()}, of PostgreSQL 17 and 18.
     */
    static final Set<String> NOT_UNRESERVED_KEYWORDS = Set.of(
        "all", "analyse", "analyze", "and", "any", "array", "as", "asc", "asymmetric", "authorization", "between", "bigint", "binary", "bit", "boolean", "both",
        "case", "cast", "char", "character", "check", "coalesce", "collate", "collation", "column", "concurrently", "constraint", "create", "cross",
        "current_catalog", "current_date", "current_role", "current_schema", "current_time", "current_timestamp", "current_user", "dec", "decimal", "default",
        "deferrable", "desc", "distinct", "do", "else", "end", "except", "exists", "extract", "false", "fetch", "float", "for", "foreign", "freeze", "from",
        "full", "grant", "greatest", "group", "grouping", "having", "ilike", "in", "initially", "inner", "inout", "int", "integer", "intersect", "interval",
        "into", "is", "isnull", "join", "json", "json_array", "json_arrayagg", "json_exists", "json_object", "json_objectagg", "json_query", "json_scalar",
        "json_serialize", "json_table", "json_value", "lateral", "leading", "least", "left", "like", "limit", "localtime", "localtimestamp", "merge_action",
        "national", "natural", "nchar", "none", "normalize", "not", "notnull", "null", "nullif", "numeric", "offset", "on", "only", "or", "order", "out",
        "outer", "overlaps", "overlay", "placing", "position", "precision", "primary", "real", "references", "returning", "right", "row", "select",
        "session_user", "setof", "similar", "smallint", "some", "substring", "symmetric", "system_user", "table", "tablesample", "then", "time", "timestamp",
        "to", "trailing", "treat", "trim", "true", "union", "unique", "user", "using", "values", "varchar", "variadic", "verbose", "when", "where", "window",
        "with", "xmlattributes", "xmlconcat", "xmlelement", "xmlexists", "xmlforest", "xmlnamespaces", "xmlparse", "xmlpi", "xmlroot", "xmlserialize",
        "xmltable");

    private PostgresIdentifiers()
    {
    }

    /**
     * The name as {@code quote_ident} writes it: bare when it is a lower-case letter or {@code _} followed by lower-case letters, digits and {@code _}, and
     * not a keyword that {@code quote_ident} quotes; otherwise in double quotes, with each double quote doubled.
     */
    static String quote(String name)
    {
        boolean bare = !name.isEmpty() && (isLower(name.charAt(0)) || name.charAt(0) == '_') && !NOT_UNRESERVED_KEYWORDS.contains(name);
        for (int i = 0; bare && i < name.length(); i++) {
            char c = name.charAt(i);
            bare = isLower(c) || (c >= '0' && c <= '9') || c == '_';
        }
        return bare ? name : "\"" + name.replace("\"", "\"\"") + "\"";
    }

    /**
     * The names of a list as PostgreSQL's {@code SplitIdentifierString} reads it, such as a {@code search_path}: separated by commas, with white space around
     * them; a name in double quotes as it is, with {@code ""} inside it as one double quote; any other name in lower case, of its ASCII letters.
     *
     * @return the names, of which one in empty double quotes is empty, or null when the text is no such list
     */
    static @Nullable List<String> split(String list)
    {
        List<String> result = new ArrayList<>();
        int i = skipSpace(list, 0);
        if (i == list.length()) {
            return result;
        }
        while (true) {
            StringBuilder name = new StringBuilder();
            if (list.charAt(i) == '"') {
                i++;
                while (true) {
                    if (i == list.length()) {
                        return null;
                    }
                    char c = list.charAt(i++);
                    if (c == '"') {
                        if (i < list.length() && list.charAt(i) == '"') {
                            name.append('"');
                            i++;
                        } else {
                            break;
                        }
                    } else {
                        name.append(c);
                    }
                }
            } else {
                int start = i;
                while (i < list.length() && list.charAt(i) != ',' && !isSpace(list.charAt(i))) {
                    char c = list.charAt(i++);
                    name.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
                }
                if (i == start) {
                    return null;
                }
            }
            result.add(name.toString());
            i = skipSpace(list, i);
            if (i == list.length()) {
                return result;
            }
            if (list.charAt(i) != ',') {
                return null;
            }
            i = skipSpace(list, i + 1);
            if (i == list.length()) {
                return null;
            }
        }
    }

    private static int skipSpace(String text, int from)
    {
        int i = from;
        while (i < text.length() && isSpace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    /** The white space of PostgreSQL's scanner. */
    private static boolean isSpace(char c)
    {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == '\u000B';
    }

    private static boolean isLower(char c)
    {
        return c >= 'a' && c <= 'z';
    }
}

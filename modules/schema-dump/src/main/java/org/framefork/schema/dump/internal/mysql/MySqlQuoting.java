package org.framefork.schema.dump.internal.mysql;

/** MySQL identifiers and string literals, as {@code SHOW CREATE} quotes them. */
final class MySqlQuoting
{

    private MySqlQuoting()
    {
    }

    static String quoteIdentifier(String identifier)
    {
        return "`" + identifier.replace("`", "``") + "`";
    }

    /** A MySQL string literal that reads back to {@code value}, on one line, in an SQL mode with backslash escapes. */
    static String quoteString(String value)
    {
        return quoteString(value, true);
    }

    /**
     * The SQL text with every string literal, which it writes with backslash escapes, written as the mode with or without them reads it: unchanged with
     * them, and in the mode {@code NO_BACKSLASH_ESCAPES} with the value of each literal quoted by {@link #quoteString(String, boolean)}. Quoted identifiers
     * stay as they are.
     */
    static String forBackslashEscapes(String sql, boolean backslashEscapes)
    {
        if (backslashEscapes) {
            return sql;
        }
        StringBuilder result = new StringBuilder();
        int at = 0;
        while (at < sql.length()) {
            char ch = sql.charAt(at);
            if (ch == '`') {
                int end = at + 1;
                while (end < sql.length() && (sql.charAt(end) != '`' || (end + 1 < sql.length() && sql.charAt(end + 1) == '`'))) {
                    end += sql.charAt(end) == '`' ? 2 : 1;
                }
                result.append(sql, at, Math.min(end + 1, sql.length()));
                at = end + 1;
            } else if (ch == '\'') {
                StringBuilder value = new StringBuilder();
                at++;
                while (at < sql.length()) {
                    char c = sql.charAt(at);
                    if (c == '\\' && at + 1 < sql.length()) {
                        value.append(unescape(sql.charAt(at + 1)));
                        at += 2;
                    } else if (c == '\'' && at + 1 < sql.length() && sql.charAt(at + 1) == '\'') {
                        value.append('\'');
                        at += 2;
                    } else if (c == '\'') {
                        at++;
                        break;
                    } else {
                        value.append(c);
                        at++;
                    }
                }
                result.append(quoteString(value.toString(), false));
            } else {
                result.append(ch);
                at++;
            }
        }
        return result.toString();
    }

    /** What a backslash and the character read as in a string literal; MySQL keeps the backslash of {@code \%} and {@code \_}. */
    private static String unescape(char ch)
    {
        return switch (ch) {
            case '0' -> "\u0000";
            case 'b' -> "\b";
            case 'n' -> "\n";
            case 'r' -> "\r";
            case 't' -> "\t";
            case 'Z' -> "\u001A";
            case '%', '_' -> "\\" + ch;
            default -> String.valueOf(ch);
        };
    }

    /**
     * A MySQL string literal that reads back to {@code value}: on one line in an SQL mode with backslash escapes, and without them, in the mode
     * {@code NO_BACKSLASH_ESCAPES}, with its line breaks as they are.
     */
    static String quoteString(String value, boolean backslashEscapes)
    {
        if (!backslashEscapes) {
            return "'" + value.replace("'", "''") + "'";
        }
        StringBuilder quoted = new StringBuilder("'");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\' -> quoted.append("\\\\");
                case '\'' -> quoted.append("''");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                default -> quoted.append(ch);
            }
        }
        return quoted.append('\'').toString();
    }
}

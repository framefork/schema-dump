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

    /** A MySQL string literal that reads back to {@code value}, on one line. */
    static String quoteString(String value)
    {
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

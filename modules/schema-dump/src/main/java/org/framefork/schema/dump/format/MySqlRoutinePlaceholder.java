package org.framefork.schema.dump.format;

import java.util.regex.Pattern;

/**
 * What stands for the body of a MySQL function or procedure when the file holds only signatures of routines: the part of the statement after the lines
 * of its signature and its comment. Calling the routine fails.
 */
public final class MySqlRoutinePlaceholder
{

    /**
     * The placeholder of a function. A function cannot signal, but its scalar subquery returns two rows, so calling it fails. {@code NO SQL} lets it load
     * with binary logging on.
     */
    public static final String FUNCTION = "    NO SQL\nRETURN (SELECT 1 UNION ALL SELECT 2)";

    private static final String PROCEDURE_START = "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = ";

    /** Matches the placeholder of a procedure, whatever its message. */
    private static final Pattern PROCEDURE = Pattern.compile(Pattern.quote(PROCEDURE_START) + "'(?:[^'\\\\\\n\\r]|''|\\\\.)*'");

    private MySqlRoutinePlaceholder()
    {
    }

    /**
     * The placeholder of a procedure, which signals the message when it is called.
     *
     * @param message the message, quoted here; a line break in it is escaped, so the placeholder stays on one line
     */
    public static String procedure(String message)
    {
        StringBuilder quoted = new StringBuilder("'");
        for (int i = 0; i < message.length(); i++) {
            char ch = message.charAt(i);
            switch (ch) {
                case '\\' -> quoted.append("\\\\");
                case '\'' -> quoted.append("''");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                default -> quoted.append(ch);
            }
        }
        return PROCEDURE_START + quoted.append('\'');
    }

    /** Whether what follows the signature of a routine is a placeholder, of a function or of a procedure with any message. */
    public static boolean isPlaceholder(String body)
    {
        return body.equals(FUNCTION) || PROCEDURE.matcher(body).matches();
    }
}

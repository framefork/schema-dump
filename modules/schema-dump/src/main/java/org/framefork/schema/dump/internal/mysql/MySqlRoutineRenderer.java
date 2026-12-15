package org.framefork.schema.dump.internal.mysql;

import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.framefork.schema.dump.CodeMode;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.RenderOptions;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.format.MySqlRoutinePlaceholder;
import org.framefork.schema.dump.internal.RenderedFile;
import org.framefork.schema.dump.internal.RenderedObject;
import org.jspecify.annotations.Nullable;

/**
 * Writes the functions and procedures of a MySQL model, for {@link MySqlRenderer}.
 *
 * <p>The header of a routine is built from what {@code information_schema.ROUTINES} and {@code PARAMETERS} say: its definer as
 * {@link RenderOptions#definer()} says, its name, one parameter per line, its return type and its comment. {@code SHOW CREATE} repeats the parameter list
 * as its author typed it, with any spelling of a type and any spacing.
 *
 * <p>With the routine mode {@link CodeMode#SIGNATURES}, a {@link MySqlRoutinePlaceholder} stands for the body. With {@link CodeMode#FULL}, the body comes
 * from {@code SHOW CREATE}, because {@code information_schema.ROUTINES.ROUTINE_DEFINITION} loses the escapes in its string literals and the character set
 * in front of them, and it loads as it did only in the SQL mode the routine was created with. The statement then stands in a {@code DELIMITER} block:
 *
 * <pre>
 * DELIMITER ;;
 * CREATE PROCEDURE `app`.`cancel_order`(
 *   IN `order_id` bigint unsigned
 * )
 * BEGIN … END
 * ;;
 * DELIMITER ;
 * </pre>
 *
 * <p>With {@link RenderOptions#storedSqlModes()}, the block sets the routine's own SQL mode before it, and the session's back after it, see
 * {@link #inSqlMode}.
 */
final class MySqlRoutineRenderer
{

    /** The characteristics in front of the comment, as {@code SHOW CREATE} prints them. */
    private static final Pattern CHARACTERISTICS = Pattern.compile("(?: {4}(?:NO SQL|READS SQL DATA|MODIFIES SQL DATA|DETERMINISTIC|SQL SECURITY INVOKER)\n)*");
    private static final String COMMENT = "    COMMENT ";

    private static final List<String> DELIMITERS = List.of(";;", "$$", "//");

    private MySqlRoutineRenderer()
    {
    }

    /**
     * The routine in the routine mode of the options, {@link CodeMode#SIGNATURES} or {@link CodeMode#FULL}.
     *
     * @param defaultCollation the default collation of all the model's schemas, or null when they differ in it
     * @throws SchemaRenderException with the mode {@link CodeMode#FULL}, when the routine is not written in SQL, or when the model does not hold its
     *     definition
     */
    static RenderedObject render(Routine routine, RenderOptions options, @Nullable String defaultCollation)
    {
        return render(routine, options, defaultCollation, options.routines());
    }

    /** As {@link #render(Routine, RenderOptions, String)}, in the mode, which the renderer may choose for a dependency object. */
    static RenderedObject render(Routine routine, RenderOptions options, @Nullable String defaultCollation, CodeMode mode)
    {
        boolean function = routine.type() == Routine.Type.FUNCTION;
        String sqlMode = Objects.requireNonNullElse(routine.sqlMode(), "");
        // The header is read in the routine's SQL mode when the file sets it, its comment and the values of its enum and set types too.
        boolean backslashEscapes = !(mode == CodeMode.FULL && options.storedSqlModes()) || backslashEscapes(sqlMode);
        String header = MySqlQuoting.forBackslashEscapes(header(routine, defaultCollation, MySqlDefiner.clause(routine.definer(), options)), backslashEscapes);
        String statement = mode == CodeMode.FULL
            ? inSqlMode(block(header + body(routine)), options.storedSqlModes() ? sqlMode : null, null)
            : header + (function ? MySqlRoutinePlaceholder.FUNCTION : MySqlRoutinePlaceholder.procedure(options.mysqlProcedurePlaceholderMessage()));
        return RenderedObject.of(function ? ObjectKind.FUNCTION : ObjectKind.PROCEDURE, routine.name().schema(), routine.name().name(), statement);
    }

    /** @param definer the {@code DEFINER=} clause with its leading space, or the empty string */
    private static String header(Routine routine, @Nullable String defaultCollation, String definer)
    {
        boolean function = routine.type() == Routine.Type.FUNCTION;
        StringBuilder header = new StringBuilder("CREATE").append(definer).append(' ').append(function ? "FUNCTION" : "PROCEDURE").append(' ').append(routine.name().sql())
            .append('(');
        if (!routine.parameters().isEmpty()) {
            List<String> parameters = routine.parameters().stream().map(parameter -> (function ? "" : parameter.mode().name() + " ")
                + Objects.requireNonNull(parameter.name(), "the name of a parameter").sql() + " " + type(parameter.type(), defaultCollation)).toList();
            header.append("\n  ").append(String.join(",\n  ", parameters)).append('\n');
        }
        header.append(')');
        DataType returnType = routine.returnType();
        if (function && returnType != null) {
            header.append(" RETURNS ").append(type(returnType, defaultCollation));
        }
        header.append('\n');
        if (routine.comment() != null) {
            header.append(COMMENT).append(MySqlQuoting.quoteString(routine.comment())).append('\n');
        }
        return header.toString();
    }

    /**
     * The characteristics and the body of the routine.
     *
     * @throws SchemaRenderException when the routine is not written in SQL, or when the model does not hold its definition
     */
    private static String body(Routine routine)
    {
        String type = routine.type() == Routine.Type.FUNCTION ? "function" : "procedure";
        String language = Objects.requireNonNullElse(routine.language(), "SQL");
        if (!language.equalsIgnoreCase("SQL")) {
            throw new SchemaRenderException("The " + type + " " + routine.name() + " is written in " + language
                + ". The routine mode full dumps only routines written in SQL: exclude it from the dump, or use the mode signatures");
        }
        String definition = routine.definition();
        if (definition == null) {
            throw new SchemaRenderException("MySQL does not show this user the body of " + routine.name()
                + ", which the routine mode full dumps. Grant the user the SHOW_ROUTINE privilege, or use the mode signatures");
        }
        return body(definition, Objects.requireNonNullElse(routine.sqlMode(), ""));
    }

    /** The statement in a {@code DELIMITER} block, without the {@code ;} at its end that {@link RenderedFile} adds. */
    static String block(String statement)
    {
        String delimiter = DELIMITERS.getFirst();
        for (int i = 1; statement.contains(delimiter); i++) {
            delimiter = i < DELIMITERS.size() ? DELIMITERS.get(i) : "$" + i + "$";
        }
        // The delimiter has a line of its own, because the body can end with a -- comment.
        return "DELIMITER " + delimiter + "\n" + statement + "\n" + delimiter + "\nDELIMITER ";
    }

    /**
     * The statement, a {@link #block} or a statement without {@code ;} in it, in the SQL mode and the time zone, which the session has only for it:
     *
     * <pre>
     * SET @saved_sql_mode = @@SESSION.sql_mode;
     * SET SESSION sql_mode = 'ANSI_QUOTES';
     * DELIMITER ;;
     * CREATE PROCEDURE …
     * ;;
     * DELIMITER ;
     * SET SESSION sql_mode = @saved_sql_mode
     * </pre>
     *
     * @param sqlMode the SQL mode, or null to leave the session's
     * @param timeZone the time zone, or null to leave the session's
     */
    static String inSqlMode(String statement, @Nullable String sqlMode, @Nullable String timeZone)
    {
        StringBuilder before = new StringBuilder();
        StringBuilder after = new StringBuilder();
        if (sqlMode != null) {
            before.append("SET @saved_sql_mode = @@SESSION.sql_mode;\nSET SESSION sql_mode = ").append(MySqlQuoting.quoteString(sqlMode)).append(";\n");
            after.append(";\nSET SESSION sql_mode = @saved_sql_mode");
        }
        if (timeZone != null) {
            before.append("SET @saved_time_zone = @@SESSION.time_zone;\nSET SESSION time_zone = ").append(MySqlQuoting.quoteString(timeZone)).append(";\n");
            after.append(";\nSET SESSION time_zone = @saved_time_zone");
        }
        return before + statement + after;
    }

    /** Whether a string literal escapes with a backslash in the SQL mode. */
    static boolean backslashEscapes(String sqlMode)
    {
        return !List.of(sqlMode.split(",")).contains("NO_BACKSLASH_ESCAPES");
    }

    /**
     * The characteristics without the comment, then the body, from a {@code SHOW CREATE FUNCTION} or {@code SHOW CREATE PROCEDURE} statement.
     *
     * @param sqlMode the routine's own SQL mode, in which the statement is written
     */
    static String body(String showCreate, String sqlMode)
    {
        // A checkout can turn the line ends of a file into either kind.
        String create = showCreate.replace("\r\n", "\n");
        int rest = create.indexOf('\n', parameterListEnd(create, sqlMode)) + 1;
        if (rest == 0) {
            throw new SchemaRenderException("Not a SHOW CREATE statement of a routine: " + showCreate);
        }
        Matcher matcher = CHARACTERISTICS.matcher(create).region(rest, create.length());
        String characteristics = matcher.lookingAt() ? matcher.group() : "";
        int body = rest + characteristics.length();
        if (create.startsWith(COMMENT, body)) {
            MySqlLexer lexer = new MySqlLexer(create.substring(body + COMMENT.length()));
            lexer.string();
            body += COMMENT.length() + lexer.offset() + 1;
        }
        return characteristics + create.substring(body);
    }

    /**
     * Where the parameter list ends, behind its closing parenthesis. {@code SHOW CREATE} prints the list as its author typed it, comments included,
     * and in the SQL mode of the routine.
     */
    private static int parameterListEnd(String create, String sqlMode)
    {
        List<String> modes = List.of(sqlMode.split(","));
        boolean backslashEscapes = backslashEscapes(sqlMode);
        boolean doubleQuotedIdentifiers = modes.contains("ANSI_QUOTES");
        int depth = 0;
        int at = 0;
        while (at < create.length()) {
            char ch = create.charAt(at);
            switch (ch) {
                case '`' -> at = quotedEnd(create, at, false);
                case '\'' -> at = quotedEnd(create, at, backslashEscapes);
                case '"' -> at = quotedEnd(create, at, backslashEscapes && !doubleQuotedIdentifiers);
                case '(' -> {
                    depth++;
                    at++;
                }
                case ')' -> {
                    depth--;
                    at++;
                    if (depth == 0) {
                        return at;
                    }
                }
                default -> {
                    if (create.startsWith("/*", at)) {
                        at = after(create, "*/", at + 2);
                    } else if (ch == '#' || (create.startsWith("--", at) && at + 2 < create.length() && Character.isWhitespace(create.charAt(at + 2)))) {
                        at = after(create, "\n", at);
                    } else {
                        at++;
                    }
                }
            }
        }
        throw new SchemaRenderException("No parameter list in the SHOW CREATE statement of a routine: " + create);
    }

    private static int quotedEnd(String sql, int start, boolean backslashEscapes)
    {
        char quote = sql.charAt(start);
        for (int at = start + 1; at < sql.length(); at++) {
            char ch = sql.charAt(at);
            if (ch == '\\' && backslashEscapes) {
                at++;
            } else if (ch == quote) {
                // A doubled quote ends one quoted part and starts the next, which changes nothing here.
                return at + 1;
            }
        }
        return sql.length();
    }

    private static int after(String sql, String end, int from)
    {
        int at = sql.indexOf(end, from);
        return at < 0 ? sql.length() : at + end.length();
    }

    /**
     * A type in MySQL's own spelling, with the character set and collation unless they are the default of every schema in the model. A type without them
     * takes the default of the database that is current when the routine is created, whatever schema the routine goes into. A character set that affects
     * the length of a text type is always there, because the length of the type depends on it.
     */
    static String type(DataType type, @Nullable String defaultCollation)
    {
        String characterSet = type.characterSet();
        String collation = type.collation();
        boolean isDefault = Objects.equals(collation, defaultCollation) && !MySqlTextTypes.affectsLength(characterSet);
        return characterSet == null || collation == null || isDefault ? type.sql() : type.sql() + " CHARACTER SET " + characterSet + " COLLATE " + collation;
    }
}

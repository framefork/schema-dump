package org.framefork.schema.dump.internal.mysql;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import org.framefork.schema.dump.Table;
import org.jspecify.annotations.Nullable;

/**
 * The table options of a {@code CREATE TABLE} as {@code SHOW CREATE TABLE} prints them: on its closing line, behind the parenthesis that closes its
 * columns, such as {@code ) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COMMENT='…'}. The options are tokenized, so a quoted value, such as a
 * table {@code COMMENT='…'} that holds such text, is never taken for an option.
 */
final class MySqlTableOptions
{

    /** The name of the option of the {@code AUTO_INCREMENT} counter. */
    static final String AUTO_INCREMENT = "AUTO_INCREMENT";

    private MySqlTableOptions()
    {
    }

    /**
     * The options of the statement, in their order, each with its name in upper case. Best-effort: it leaves out options in version comments, such as
     * {@code /*!50100 TABLESPACE `t` *}{@code /}.
     */
    static List<Table.Option> of(String createTable)
    {
        String line = closingLine(createTable);
        return line == null ? List.of() : options(line);
    }

    /**
     * The statement without the options the predicate takes. Unlike {@link #of}, it reads the tokens inside a version comment as options too, as the
     * renderer has always stripped them, and it reads the value of an option only when it strips the option.
     */
    static String without(String createTable, Predicate<Table.Option> stripped)
    {
        String[] lines = createTable.split("\n", -1);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].startsWith(")")) {
                lines[i] = withoutOptionsOfClosingLine(lines[i], stripped);
                break;
            }
        }
        return String.join("\n", lines);
    }

    private static String withoutOptionsOfClosingLine(String line, Predicate<Table.Option> stripped)
    {
        MySqlLexer lexer = new MySqlLexer(line);
        StringBuilder result = new StringBuilder();
        int copied = 0;
        while (!lexer.done()) {
            int start = lexer.position();
            String token = lexer.next();
            if (token.equalsIgnoreCase("DEFAULT") && lexer.peek().toUpperCase(Locale.ROOT).startsWith("CHARSET=")) {
                token = "DEFAULT " + lexer.next();
            }
            int equals = token.indexOf('=');
            if (equals < 0) {
                continue;
            }
            boolean separateValue = equals == token.length() - 1;
            Table.Option option = new Table.Option(token.substring(0, equals).toUpperCase(Locale.ROOT), separateValue ? lexer.peek() : token.substring(equals + 1));
            if (!stripped.test(option)) {
                continue;
            }
            if (separateValue) {
                lexer.next();
            }
            // The option goes together with the space in front of it.
            int from = start > 0 && line.charAt(start - 1) == ' ' ? start - 1 : start;
            result.append(line, copied, from);
            copied = lexer.offset();
        }
        return result.append(line, Math.min(copied, line.length()), line.length()).toString().stripTrailing();
    }

    /** The options of the closing line, in their order. */
    private static List<Table.Option> options(String line)
    {
        List<Table.Option> result = new ArrayList<>();
        MySqlLexer lexer = new MySqlLexer(line);
        while (!lexer.done()) {
            String token = optionToken(lexer);
            if (token.equals("/") && lexer.peek().equals("*")) {
                skipComment(lexer);
                continue;
            }
            int equals = token.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String value = token.substring(equals + 1);
            if (value.isEmpty()) {
                // A list, such as UNION=(`a`,`b`), is a value of its own.
                value = lexer.peek().equals("(") ? "(" + lexer.parenthesised() + ")" : lexer.next();
            }
            result.add(new Table.Option(token.substring(0, equals).toUpperCase(Locale.ROOT), value));
        }
        return result;
    }

    /** Reads up to the end of the comment whose {@code /} the lexer read. */
    private static void skipComment(MySqlLexer lexer)
    {
        lexer.next();
        while (!lexer.done()) {
            if (lexer.next().equals("*") && lexer.peek().equals("/")) {
                lexer.next();
                return;
            }
        }
    }

    /**
     * The next token, with an option's name of two words as one: {@code DEFAULT CHARSET=…}, {@code DATA DIRECTORY=…} and {@code INDEX DIRECTORY=…}. The
     * lexer reads {@code ENGINE=InnoDB} as one word; a quoted value, such as {@code COMMENT='…'}, is a token of its own after the word {@code COMMENT=}.
     */
    private static String optionToken(MySqlLexer lexer)
    {
        String token = lexer.next();
        // Not done(), which would move the lexer's offset over the whitespace behind the token.
        String next = lexer.peek().toUpperCase(Locale.ROOT);
        boolean joined = (token.equalsIgnoreCase("DEFAULT") && next.startsWith("CHARSET="))
            || ((token.equalsIgnoreCase("DATA") || token.equalsIgnoreCase("INDEX")) && next.startsWith("DIRECTORY="));
        return joined ? token + " " + lexer.next() : token;
    }

    private static @Nullable String closingLine(String createTable)
    {
        String[] lines = createTable.split("\n", -1);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].startsWith(")")) {
                return lines[i];
            }
        }
        return null;
    }
}

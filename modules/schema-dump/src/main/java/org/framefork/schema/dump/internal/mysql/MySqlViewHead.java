package org.framefork.schema.dump.internal.mysql;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What stands in front of a view's select, in {@code CREATE … VIEW `v` (`x`,`y`) AS select …}.
 *
 * @param columns the view's column list, which names its columns instead of the select's aliases, or null when it has none
 * @param selectStart where the select starts in the statement
 */
record MySqlViewHead(@Nullable List<String> columns, int selectStart)
{

    /** The head of a {@code CREATE VIEW} statement as {@code SHOW CREATE VIEW} prints it. */
    static MySqlViewHead of(String createView)
    {
        MySqlLexer lexer = new MySqlLexer(createView);
        while (!lexer.done() && !lexer.peekIs("VIEW")) {
            lexer.next();
        }
        lexer.expect("VIEW");
        lexer.identifier();
        if (lexer.peek().equals(".")) {
            lexer.next();
            lexer.identifier();
        }
        List<String> columns = lexer.peek().equals("(") ? identifierList(lexer) : null;
        lexer.expect("AS");
        return new MySqlViewHead(columns, lexer.position());
    }

    private static List<String> identifierList(MySqlLexer lexer)
    {
        MySqlLexer inner = new MySqlLexer(lexer.parenthesised());
        List<String> result = new ArrayList<>();
        while (!inner.done()) {
            result.add(inner.identifier());
            if (!inner.done()) {
                inner.expect(",");
            }
        }
        return result;
    }
}

package org.framefork.schema.dump.mysql;

import java.util.ArrayList;
import java.util.List;
import org.framefork.schema.dump.ViewColumnHeader;
import org.jspecify.annotations.Nullable;

/** Reads the parts of a view's {@code CREATE VIEW} statement and of its select that the dumper needs. */
final class MySqlViewParser
{

    private MySqlViewParser()
    {
    }

    /** A table or view by schema and name. */
    record SchemaObject(String schema, String name)
    {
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

    /**
     * What stands in front of a view's select, in {@code CREATE … VIEW `v` (`x`,`y`) AS select …}.
     *
     * @param columns the view's column list, which names its columns instead of the select's aliases, or null when it has none
     * @param selectStart where the select starts in the statement
     */
    record ViewHead(@Nullable List<String> columns, int selectStart)
    {
    }

    /** The {@link ViewHead} of a {@code CREATE VIEW} statement as {@code SHOW CREATE VIEW} prints it. */
    static ViewHead viewHead(String createView)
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
        return new ViewHead(columns, lexer.position());
    }

    /**
     * A view's select that names only columns of one table, each fully qualified and with an alias: {@code select `s`.`t`.`c` AS `c`, … from `s`.`t`}.
     * Such a view's column types are its table's, so a reader can type it without a {@link ViewColumnHeader}, and the dumper's
     * {@link ViewColumnHeader.Mode#WHEN_NEEDED} mode writes no header above it.
     *
     * @param source the table the view selects from
     * @param columns the (source column, alias) pairs, in select order
     */
    record PlainProjection(SchemaObject source, List<String[]> columns)
    {
    }

    /** The select as a {@link PlainProjection}, or null when it is none. */
    static @Nullable PlainProjection plainProjection(String select)
    {
        return plainProjection(select, null);
    }

    /**
     * The select as a {@link PlainProjection}, or null when it is none.
     *
     * @param schema the schema of a table without one, as mysqldump prints the tables of the view's own schema, or null to take no such table
     */
    static @Nullable PlainProjection plainProjection(String select, @Nullable String schema)
    {
        MySqlLexer lexer = new MySqlLexer(select);
        try {
            lexer.expect("select");
            if (lexer.peekIs("distinct")) {
                lexer.next();
            }
            SchemaObject source = null;
            List<String[]> columns = new ArrayList<>();
            while (true) {
                List<String> path = path(lexer);
                SchemaObject table = table(path.subList(0, path.size() - 1), schema);
                String column = path.getLast();
                lexer.expect("AS");
                columns.add(new String[] {column, lexer.identifier()});
                if (source != null && !source.equals(table)) {
                    return null;
                }
                source = table;
                if (lexer.peek().equals(",")) {
                    lexer.next();
                    continue;
                }
                lexer.expect("from");
                return source.equals(table(path(lexer), schema)) && lexer.done() ? new PlainProjection(source, columns) : null;
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The parts of a name with dots. */
    private static List<String> path(MySqlLexer lexer)
    {
        List<String> result = new ArrayList<>(List.of(lexer.identifier()));
        while (lexer.peek().equals(".")) {
            lexer.next();
            result.add(lexer.identifier());
        }
        return result;
    }

    /** @throws IllegalArgumentException when the path names no table */
    private static SchemaObject table(List<String> path, @Nullable String defaultSchema)
    {
        if (path.size() == 2) {
            return new SchemaObject(path.getFirst(), path.getLast());
        }
        if (path.size() == 1 && defaultSchema != null) {
            return new SchemaObject(defaultSchema, path.getFirst());
        }
        throw new IllegalArgumentException("no table: " + path);
    }

}

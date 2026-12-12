package org.framefork.schema.dump.internal.mysql;

/**
 * Tokens of one element of MySQL's canonical DDL: {@code `identifier`}, {@code 'string'}, parentheses, commas, dots, words and numbers,
 * and every other character on its own. {@link #parenthesised()} returns the raw text inside a balanced pair.
 */
final class MySqlLexer
{

    private final String source;
    private int pos;

    MySqlLexer(String source)
    {
        this.source = source;
    }

    /** Where the lexer stands: right after the last token read, before any whitespace. */
    int offset()
    {
        return pos;
    }

    /** Where the next token starts, after any whitespace. */
    int position()
    {
        skipWhitespace();
        return pos;
    }

    boolean done()
    {
        skipWhitespace();
        return pos >= source.length();
    }

    String peek()
    {
        int saved = pos;
        String token = next();
        pos = saved;
        return token;
    }

    boolean peekIs(String word)
    {
        return !done() && peek().equalsIgnoreCase(word);
    }

    String next()
    {
        skipWhitespace();
        if (pos >= source.length()) {
            return "";
        }
        int start = pos;
        char ch = source.charAt(pos);
        if (ch == '`') {
            pos++;
            while (true) {
                int close = source.indexOf('`', pos);
                if (close < 0) {
                    throw fail("unterminated identifier");
                }
                pos = close + 1;
                // A backtick inside an identifier is doubled.
                if (pos < source.length() && source.charAt(pos) == '`') {
                    pos++;
                } else {
                    break;
                }
            }
        } else if (ch == '\'') {
            pos++;
            while (true) {
                if (pos >= source.length()) {
                    throw fail("unterminated string");
                }
                char c = source.charAt(pos);
                if (c == '\\') {
                    pos += 2;
                } else if (c == '\'' && pos + 1 < source.length() && source.charAt(pos + 1) == '\'') {
                    pos += 2;
                } else if (c == '\'') {
                    pos++;
                    break;
                } else {
                    pos++;
                }
            }
        } else if (ch == '(' || ch == ')' || ch == ',' || ch == '.') {
            pos++;
        } else if (ch == 'b' && pos + 1 < source.length() && source.charAt(pos + 1) == '\'') {
            // The b of a bit literal b'0'; the string follows as the next token.
            pos++;
        } else if (Character.isLetterOrDigit(ch) || ch == '_') {
            while (pos < source.length() && isWordChar(source.charAt(pos))) {
                pos++;
            }
        } else {
            pos++;
        }
        return source.substring(start, pos);
    }

    void expect(String word)
    {
        String token = next();
        if (!token.equalsIgnoreCase(word)) {
            throw fail("expected " + word + ", got " + (token.isEmpty() ? "the end" : token));
        }
    }

    String identifier()
    {
        String token = next();
        if (!token.startsWith("`")) {
            throw fail("expected an identifier, got " + (token.isEmpty() ? "the end" : token));
        }
        return unquoteIdentifier(token);
    }

    String string()
    {
        String token = next();
        if (!token.startsWith("'")) {
            throw fail("expected a string, got " + (token.isEmpty() ? "the end" : token));
        }
        return token;
    }

    String parenthesised()
    {
        expect("(");
        int start = pos;
        int depth = 1;
        while (depth > 0) {
            String token = next();
            if (token.isEmpty()) {
                throw fail("unbalanced parentheses");
            }
            if (token.equals("(")) {
                depth++;
            } else if (token.equals(")")) {
                depth--;
            }
        }
        return source.substring(start, pos - 1);
    }

    IllegalArgumentException fail(String message)
    {
        return new IllegalArgumentException(message + " at position " + pos + " in: " + source);
    }

    static String unquoteIdentifier(String token)
    {
        return token.substring(1, token.length() - 1).replace("``", "`");
    }

    private void skipWhitespace()
    {
        while (pos < source.length() && Character.isWhitespace(source.charAt(pos))) {
            pos++;
        }
    }

    private static boolean isWordChar(char ch)
    {
        return Character.isLetterOrDigit(ch) || ch == '_' || ch == '-' || ch == '=';
    }
}

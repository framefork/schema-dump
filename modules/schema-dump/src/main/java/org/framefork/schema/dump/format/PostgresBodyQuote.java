package org.framefork.schema.dump.format;

import java.util.regex.Pattern;

/**
 * The comments around the body of a PostgreSQL routine that PostgreSQL keeps parsed and prints without dollar quotes, such as {@code BEGIN ATOMIC … END}.
 * They do what dollar quotes do for any other body: a reader finds the end of the body at the second one, without parsing it. Each is
 * {@code /*$body$*}{@code /} or, when the body holds that, {@code /*$body1$*}{@code /} and so on.
 */
public final class PostgresBodyQuote
{

    /** Matches one quote. */
    public static final Pattern QUOTE = Pattern.compile("/\\*\\$body\\d*\\$\\*/");

    private PostgresBodyQuote()
    {
    }

    /** The first quote that the body does not hold. */
    public static String quoteFor(String body)
    {
        String quote = "/*$body$*/";
        for (int i = 1; body.contains(quote); i++) {
            quote = "/*$body" + i + "$*/";
        }
        return quote;
    }

    /** The body between two quotes, each on a line of its own. */
    public static String quote(String body)
    {
        String quote = quoteFor(body);
        return quote + "\n" + body + "\n" + quote;
    }

    /** Whether the text is a quote. */
    public static boolean isQuote(String text)
    {
        return QUOTE.matcher(text).matches();
    }
}

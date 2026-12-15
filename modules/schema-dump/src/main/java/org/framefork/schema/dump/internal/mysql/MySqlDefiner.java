package org.framefork.schema.dump.internal.mysql;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.framefork.schema.dump.RenderOptions;
import org.jspecify.annotations.Nullable;

/** The {@code DEFINER=} of a MySQL view, routine, trigger or event, as {@link RenderOptions#definer()} says, for {@link MySqlRenderer}. */
final class MySqlDefiner
{

    /** The definer of a {@code SHOW CREATE} statement, in front of which only {@code CREATE} and a view's algorithm stand. */
    private static final Pattern DEFINER = Pattern.compile("^(CREATE(?: ALGORITHM=\\w+)?) DEFINER=`(?:[^`]|``)*`@`(?:[^`]|``)*`");

    private MySqlDefiner()
    {
    }

    /**
     * The {@code DEFINER=} clause with a leading space, or the empty string.
     *
     * @param definer the object's definer, as {@code user@host} the way {@code information_schema} prints it, or null when the model does not hold it
     */
    static String clause(@Nullable String definer, RenderOptions options)
    {
        String account = switch (options.definer()) {
            case KEEP -> definer;
            case STRIP -> null;
            case REWRITE -> Objects.requireNonNull(options.definerAccount(), "the account of the definer mode REWRITE");
        };
        return account == null ? "" : " DEFINER=" + account(account);
    }

    /** The {@code SHOW CREATE} statement with its {@code DEFINER=} as the options say: kept, left out, or replaced by their account. */
    static String in(String showCreate, RenderOptions options)
    {
        return switch (options.definer()) {
            case KEEP -> showCreate;
            case STRIP -> without(showCreate);
            case REWRITE -> DEFINER.matcher(showCreate).replaceFirst("$1" + Matcher.quoteReplacement(clause(null, options)));
        };
    }

    /** The account {@code user@host} quoted as {@code SHOW CREATE} quotes it, {@code `user`@`host`}. The host is what follows the last {@code @}. */
    static String account(String account)
    {
        int at = account.lastIndexOf('@');
        if (at < 0) {
            throw new IllegalArgumentException("A MySQL account is user@host, not " + account);
        }
        return MySqlQuoting.quoteIdentifier(account.substring(0, at)) + "@" + MySqlQuoting.quoteIdentifier(account.substring(at + 1));
    }

    /** The {@code SHOW CREATE} statement without its {@code DEFINER=}. */
    static String without(String showCreate)
    {
        return DEFINER.matcher(showCreate).replaceFirst("$1");
    }
}

package org.framefork.schema.dump.internal.mysql;

import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The lengths of the {@code text} types. Their storage has a fixed number of bytes, and MySQL reports a length in characters, as many as fit when each
 * takes the fewest bytes the character set allows.
 */
final class MySqlTextTypes
{

    /** The character sets whose characters take more than one byte each, at the fewest. */
    private static final Set<String> MULTI_BYTE = Set.of("ucs2", "utf16", "utf16le", "utf32");

    private MySqlTextTypes()
    {
    }

    /** Whether the lengths of the {@code text} types differ in this character set from what they are in most others. */
    static boolean affectsLength(@Nullable String characterSet)
    {
        return characterSet != null && MULTI_BYTE.contains(characterSet.toLowerCase(Locale.ROOT));
    }
}

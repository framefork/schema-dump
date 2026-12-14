package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An index of a table or a materialized view that no constraint owns.
 *
 * @param name the index's name
 * @param definition the {@code CREATE INDEX} statement as the database prints it
 * @param dependsOn the objects that the index uses, such as the functions of its expressions, as {@link DatabaseObject#dependsOn()} records them; its
 *     table's {@code dependsOn} holds them too
 * @param parent the index of the partitioned table that this index of a partition is attached to, in the partitioned table's schema, or null
 */
public record Index(Identifier name, String definition, List<Reference> dependsOn, @Nullable Identifier parent)
{

    public Index
    {
        dependsOn = List.copyOf(dependsOn);
    }

    /** An index that uses no other object and is attached to no other index. */
    public Index(Identifier name, String definition)
    {
        this(name, definition, List.of(), null);
    }
}

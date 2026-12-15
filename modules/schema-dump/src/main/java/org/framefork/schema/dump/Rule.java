package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A PostgreSQL rule on a loaded table or view, other than the {@code _RETURN} rule that makes a view. Its name is unique only on its table.
 *
 * @param name the table's schema and the rule's name
 * @param table the table or view it is on
 * @param definition its {@code CREATE RULE} statement as PostgreSQL's {@code pg_get_ruledef} prints it, without the terminating {@code ;}
 * @param state when it fires
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record Rule(ObjectName name, ObjectName table, String definition, Trigger.FiringState state, @Nullable String comment, boolean dependency, List<Reference> dependsOn)
    implements DatabaseObject
{

    public Rule
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.RULE;
    }
}

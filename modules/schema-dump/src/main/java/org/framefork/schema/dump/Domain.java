package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A domain.
 *
 * @param name the domain's schema and name
 * @param baseType the type it constrains
 * @param collation its collation in SQL, with its schema, when it is not the collation of its base type; null otherwise
 * @param notNull whether it has a {@code NOT NULL} constraint
 * @param checks its check constraints, by name
 * @param defaultValue its default as the database prints it, or null
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 */
public record Domain(ObjectName name, DataType baseType, @Nullable String collation, boolean notNull, List<Check> checks, @Nullable String defaultValue,
    @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable Access access) implements DatabaseObject
{

    /** Without access. */
    public Domain(ObjectName name, DataType baseType, @Nullable String collation, boolean notNull, List<Check> checks, @Nullable String defaultValue, @Nullable String comment, boolean dependency,
        List<Reference> dependsOn)
    {
        this(name, baseType, collation, notNull, checks, defaultValue, comment, dependency, dependsOn, null);
    }

    public Domain
    {
        checks = List.copyOf(checks);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.DOMAIN;
    }

    /**
     * A check constraint of a domain.
     *
     * @param name the constraint's name
     * @param definition the constraint as the database prints it, such as {@code CHECK ((VALUE > 0))}, with {@code NOT VALID} at the end when it is not
     *     validated
     * @param validated whether the database checked it against the values; false for one added {@code NOT VALID}
     */
    public record Check(Identifier name, String definition, boolean validated)
    {

        /** A validated check. */
        public Check(Identifier name, String definition)
        {
            this(name, definition, true);
        }
    }
}

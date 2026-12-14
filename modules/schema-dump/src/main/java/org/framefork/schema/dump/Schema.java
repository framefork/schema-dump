package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A schema that the load options name.
 *
 * @param name the schema, as both the schema and the name
 * @param comment the schema's comment, or null
 * @param defaultCollation the collation of the schema's text types that name none, on MySQL; null on PostgreSQL
 * @param dependency see {@link DatabaseObject#dependency()}: a MySQL schema that the load options leave out of their kinds, loaded for the default
 *     collation that the routines need
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 * @param defaultCharacterSet the character set of the schema's text types that name none, on MySQL; null on PostgreSQL
 */
public record Schema(ObjectName name, @Nullable String comment, @Nullable String defaultCollation, boolean dependency, List<Reference> dependsOn, @Nullable Access access,
    @Nullable String defaultCharacterSet) implements DatabaseObject
{

    /** Without the default character set. */
    public Schema(ObjectName name, @Nullable String comment, @Nullable String defaultCollation, boolean dependency, List<Reference> dependsOn, @Nullable Access access)
    {
        this(name, comment, defaultCollation, dependency, dependsOn, access, null);
    }

    /** Without access. */
    public Schema(ObjectName name, @Nullable String comment, @Nullable String defaultCollation, boolean dependency, List<Reference> dependsOn)
    {
        this(name, comment, defaultCollation, dependency, dependsOn, null);
    }

    public Schema
    {
        dependsOn = List.copyOf(dependsOn);
    }

    /** A selected schema without a default collation, as every PostgreSQL schema is. */
    public Schema(ObjectName name, @Nullable String comment)
    {
        this(name, comment, null, false, List.of());
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.SCHEMA;
    }
}

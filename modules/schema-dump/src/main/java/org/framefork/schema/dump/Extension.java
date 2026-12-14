package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A PostgreSQL extension, in a loaded schema, which holds the objects it creates. {@code plpgsql} is not loaded: every database has it.
 *
 * @param name the schema of its objects and the extension's own name
 * @param version its installed version
 * @param comment its comment, or null; its control file sets it, so a file that creates the extension does not state it
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record Extension(ObjectName name, String version, @Nullable String comment, boolean dependency, List<Reference> dependsOn) implements DatabaseObject
{

    public Extension
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.EXTENSION;
    }
}

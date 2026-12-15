package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A MySQL event, which the event scheduler runs on its schedule. Its name is unique in its schema.
 *
 * @param name the event's schema and name
 * @param definition its statement as {@code SHOW CREATE EVENT} prints it, untouched, in the event's {@link #sqlMode()} and {@link #timeZone()}, which
 *     names neither the event's schema nor, in the times of its schedule, the time zone they are in
 * @param definer the account it runs as, as {@code user@host} the way {@code information_schema.EVENTS} prints it
 * @param sqlMode the SQL mode it was created in
 * @param timeZone the time zone it was created in, in which the times of its schedule are, such as {@code SYSTEM} or {@code +02:00}
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 */
public record Event(ObjectName name, String definition, String definer, String sqlMode, String timeZone, @Nullable String comment, boolean dependency,
    List<Reference> dependsOn) implements DatabaseObject
{

    public Event
    {
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return ObjectKind.EVENT;
    }
}

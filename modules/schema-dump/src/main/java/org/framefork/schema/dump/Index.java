package org.framefork.schema.dump;

/**
 * An index of a table or a materialized view that no constraint owns.
 *
 * @param name the index's name
 * @param definition the {@code CREATE INDEX} statement as the database prints it
 */
public record Index(Identifier name, String definition)
{
}

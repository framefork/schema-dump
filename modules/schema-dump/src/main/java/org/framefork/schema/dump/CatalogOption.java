package org.framefork.schema.dump;

/**
 * An option as the PostgreSQL catalog stores it in a list of {@code name=value} texts, such as an option of a foreign server or of a view.
 *
 * @param name the option's name, such as {@code host} or {@code security_barrier}
 * @param value its value as text, without quotes
 */
public record CatalogOption(String name, String value)
{
}

package org.framefork.schema.dump;

/**
 * The name of an object in its schema. For a schema itself, {@link #schema()} and {@link #name()} are both the schema's name. A MySQL data type has no
 * schema: its schema is empty, and {@link #sql()} and {@link #toString()} give the name alone.
 *
 * @param schema the schema as the catalog stores its name
 * @param name the object's name as the catalog stores it
 * @param quotedSchema the schema as an SQL identifier, quoted where the database needs it
 * @param quotedName the object's name as an SQL identifier, quoted where the database needs it
 */
public record ObjectName(String schema, String name, String quotedSchema, String quotedName)
{

    /** The name qualified with the schema in SQL: {@code schema.name} with each part quoted where the database needs it, or the name alone without a schema. */
    public String sql()
    {
        return schema.isEmpty() ? quotedName : quotedSchema + "." + quotedName;
    }

    /** Whether this is the object of the schema and name, as the catalog stores them. */
    public boolean is(String schema, String name)
    {
        return this.schema.equals(schema) && this.name.equals(name);
    }

    @Override
    public String toString()
    {
        return schema.isEmpty() ? name : schema + "." + name;
    }
}

package org.framefork.schema.dump;

import java.util.List;

/**
 * What {@link SchemaLoader} read of a database: the objects the {@link LoadOptions} select, and the ones they need, which carry
 * {@link DatabaseObject#dependency()}. It holds facts, never rendered text.
 *
 * <p>The model's types are records, which makes them easy to read and to build in a test, and hard to evolve compatibly. Until 1.0, any minor version
 * may change them: add, rename or remove a component, or add a type. Code that reads or builds a model pins an exact version of this library.
 *
 * @param dialect the database it was loaded from
 * @param schemas the schemas it was loaded from, the ones the load options name or else the connection's default ones
 * @param objects the objects, in no particular order; {@link SchemaRenderer} orders what it writes
 */
public record SchemaModel(Dialect dialect, List<String> schemas, List<DatabaseObject> objects)
{

    public SchemaModel
    {
        schemas = List.copyOf(schemas);
        objects = List.copyOf(objects);
    }

    /** The objects of one type, such as {@code objects(Table.class)}. */
    public <T extends DatabaseObject> List<T> objects(Class<T> type)
    {
        return objects.stream().filter(type::isInstance).map(type::cast).toList();
    }
}

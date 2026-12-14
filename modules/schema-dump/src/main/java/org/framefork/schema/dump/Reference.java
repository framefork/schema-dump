package org.framefork.schema.dump;

import java.util.List;

/**
 * An edge of {@link DatabaseObject#dependsOn()}: an object of the model that another one needs.
 *
 * @param kind the kind of the object it points to
 * @param name the name of the object it points to
 * @param argumentTypes for a function or procedure, its {@link Routine#argumentTypes()}, so the reference names one PostgreSQL overload; empty for every other
 *     kind. MySQL has no overloads: there a reference names a routine by its kind and name, and may leave the argument types empty, as
 *     {@code information_schema} does not state them
 * @param reason why the object needs it
 */
public record Reference(ObjectKind kind, ObjectName name, List<DataType> argumentTypes, Reason reason)
{

    public Reference
    {
        argumentTypes = List.copyOf(argumentTypes);
    }

    /** A reference to an object that is no function or procedure. */
    public Reference(ObjectKind kind, ObjectName name, Reason reason)
    {
        this(kind, name, List.of(), reason);
    }

    /** A reference to the object, with the argument types of a routine. */
    public static Reference to(DatabaseObject object, Reason reason)
    {
        return new Reference(object.kind(), object.name(), object instanceof Routine routine ? routine.argumentTypes() : List.of(), reason);
    }

    /** Why an object needs another one. */
    public enum Reason
    {
        /** A function returns rows of the table, view or composite type. */
        ROW_TYPE,
        /** A column or attribute is of the domain. */
        COLUMN_TYPE,
        /** A domain is based on the domain. */
        BASE_TYPE,
        /**
         * A foreign key of the table references the table. It never makes the referenced table a dependency object, and it does not order the table's own
         * statement: the table needs the referenced one only for the foreign key, which a file adds after both.
         */
        FOREIGN_KEY,
        /**
         * The object reads the table, view, materialized view or sequence, such as a view in its select, a column default that takes the next value of a
         * sequence, or a function written in SQL in its body.
         */
        VIEW_USAGE,
        /** The object calls the function or procedure, such as in a view's select, a column default, a check, an index or a routine's body. */
        ROUTINE_USAGE,
        /** The object uses the type, other than a column or an attribute of a domain, such as a column of an enum, a parameter or a range's subtype. */
        TYPE_USAGE,
        /** The table inherits from the table, or is a partition of it. */
        INHERITANCE,
        /**
         * The sequence belongs to a column of the table, so dropping the column drops it. It does not order the sequence's own statement, as the column
         * usually takes the sequence's next value: a file states the ownership after both.
         */
        OWNED_BY,
        /** The object uses an object that an extension owns; the reference points to the extension, which creates it. */
        EXTENSION_MEMBER,
        /** A foreign table reads from the foreign server, or a server uses the foreign-data wrapper. */
        SERVER_USAGE,
        /** The object belongs to the extension, which creates it: the model holds it only as a dependency, or with the load option to read such objects. */
        EXTENSION_OBJECT,
        /** A MySQL trigger is on the table. */
        TRIGGER_TABLE,
        /**
         * A MySQL trigger fires right after the trigger of the same table, timing and event, so a file creates it after that one. Only the statements of a
         * rendered file have such an edge: a reference cannot name a trigger.
         */
        TRIGGER_ORDER,
    }
}

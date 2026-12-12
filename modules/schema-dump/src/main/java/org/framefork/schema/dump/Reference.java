package org.framefork.schema.dump;

/**
 * An edge of {@link DatabaseObject#dependsOn()}: an object of the model that another one needs.
 *
 * @param kind the kind of the object it points to
 * @param name the name of the object it points to
 * @param reason why the object needs it
 */
public record Reference(ObjectKind kind, ObjectName name, Reason reason)
{

    /** Why an object needs another one. */
    public enum Reason
    {
        /** A function returns rows of the table, view or composite type. */
        ROW_TYPE,
        /** A column or attribute is of the domain. */
        COLUMN_TYPE,
        /** A domain is based on the domain. */
        BASE_TYPE,
    }
}

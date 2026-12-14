package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Who owns a PostgreSQL object and who may use it.
 *
 * @param owner the role that owns the object
 * @param privileges the privileges on the object and on its columns, from its access control list, or the default ones when it has none, in the order of
 *     their grantee, column and privilege
 * @param defaultPrivileges the privileges that the object has without any {@code GRANT} or {@code REVOKE}: the initial privileges of an object that every
 *     new database has, such as the schema {@code public}, from {@code pg_init_privs}, else the default ones of its kind and owner; a file states how
 *     {@link #privileges()} differ from them
 */
public record Access(String owner, List<Privilege> privileges, List<Privilege> defaultPrivileges)
{

    public Access
    {
        privileges = List.copyOf(privileges);
        defaultPrivileges = List.copyOf(defaultPrivileges);
    }

    /**
     * One privilege of one role.
     *
     * @param grantor the role that granted it
     * @param grantee the role that holds it, or the empty string for {@code PUBLIC}
     * @param privilege the privilege, such as {@code SELECT} or {@code EXECUTE}
     * @param grantable whether the grantee may grant it on
     * @param column the column it is limited to, or null for the whole object
     */
    public record Privilege(String grantor, String grantee, String privilege, boolean grantable, @Nullable Identifier column)
    {
    }
}

package org.framefork.schema.dump.internal.mysql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class MySqlGrantsTest
{

    @Test
    void readsGlobalAndSchemaPrivileges()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT USAGE ON *.* TO `reader`@`%`",
            "GRANT SELECT, SHOW VIEW ON `shop`.* TO `reader`@`%`",
            "GRANT TRIGGER ON `a\\_b`.* TO `reader`@`%`",
            "GRANT `app_reader_role`@`%` TO `reader`@`%`"), false);

        assertThat(grants.hasGlobal("SELECT")).isFalse();
        assertThat(grants.hasOn("SELECT", "shop")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
        assertThat(grants.hasOn("TRIGGER", "a_b")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "axb")).isFalse();
    }

    @Test
    void allPrivilegesCoverEveryPrivilege()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT ALL PRIVILEGES ON *.* TO `root`@`%` WITH GRANT OPTION"), false);

        assertThat(grants.hasGlobal("SELECT")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shop")).isTrue();
    }

    @Test
    void aWildcardSchemaGrantCoversTheSchemasItMatches()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT SELECT, TRIGGER ON `shop%`.* TO `reader`@`%`", "GRANT SELECT ON `odd``name`.* TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "shop_archive")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "other")).isFalse();
        assertThat(grants.hasOn("SELECT", "odd`name")).isTrue();
    }

    @Test
    void underPartialRevokesASchemaGrantNamesItsSchemaCharacterForCharacter()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT TRIGGER ON `shop%`.* TO `reader`@`%`", "GRANT TRIGGER ON `a\\_b`.* TO `reader`@`%`"), true);

        assertThat(grants.hasOn("TRIGGER", "shop_archive")).isFalse();
        assertThat(grants.hasOn("TRIGGER", "shop%")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "a_b")).isFalse();
        assertThat(grants.hasOn("TRIGGER", "a\\_b")).isTrue();
    }

    @Test
    void aPartialRevokeWinsOverASchemaGrantOfAnotherRole()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, TRIGGER ON *.* TO `reader`@`%`",
            "GRANT TRIGGER ON `shop_audit`.* TO `reader`@`%`",
            "REVOKE TRIGGER ON `shop_audit`.* FROM `reader`@`%`"), true);

        assertThat(grants.hasOn("TRIGGER", "shop_audit")).isFalse();
    }

    @Test
    void anExactSchemaGrantHidesTheWildcardGrantsThatMatch()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT SELECT ON `shop`.* TO `reader`@`%`", "GRANT SELECT, TRIGGER ON `sh%`.* TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
        assertThat(grants.hasOn("SELECT", "shop")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shoe")).isTrue();
    }

    @Test
    void anEscapedSchemaGrantIsOnePatternAmongTheOthersThatMatch()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT SELECT, TRIGGER ON `a\\_b`.* TO `reader`@`%`", "GRANT SELECT ON `a%`.* TO `reader`@`%`",
            "GRANT SELECT, TRIGGER ON `shop\\_audit`.* TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "a_b")).isFalse();
        assertThat(grants.hasOn("SELECT", "a_b")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shop_audit")).isTrue();
    }

    @Test
    void everyWildcardGrantThatMatchesMustCarryThePrivilege()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT SELECT ON `shop%`.* TO `reader`@`%`", "GRANT SELECT, TRIGGER ON `s%`.* TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "shop_archive")).isFalse();
        assertThat(grants.hasOn("SELECT", "shop_archive")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "sales")).isTrue();
    }

    @Test
    void readsNamesInDoubleQuotesAndWithoutQuotes()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, TRIGGER ON *.* TO \"reader\"@\"%\"",
            "REVOKE TRIGGER ON \"shop\".* FROM \"reader\"@\"%\"",
            "REVOKE TRIGGER ON archive.* FROM reader@%",
            "GRANT EVENT ON \"odd\"\"name\".* TO \"reader\"@\"%\""), true);

        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
        assertThat(grants.hasOn("TRIGGER", "archive")).isFalse();
        assertThat(grants.hasOn("TRIGGER", "other")).isTrue();
        assertThat(grants.hasOn("EVENT", "odd\"name")).isTrue();
    }

    @Test
    void aRevokeThatDoesNotParseKeepsEveryGrantFromConfirmingASchema()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, TRIGGER ON *.* TO `reader`@`%`",
            "GRANT EVENT ON `shop`.* TO `reader`@`%`",
            "REVOKE TRIGGER ON my shop.* FROM `reader`@`%`"), true);

        assertThat(grants.hasGlobal("TRIGGER")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "other")).isFalse();
        assertThat(grants.hasOn("EVENT", "shop")).isFalse();
    }

    @Test
    void aSchemaGrantThatDoesNotParseKeepsTheSchemaGrantsFromConfirmingASchema()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, TRIGGER ON `sh%`.* TO `reader`@`%`",
            "GRANT SELECT ON my shop.* TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
    }

    @Test
    void aPartialRevokeTakesAGlobalPrivilegeAwayFromItsSchema()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, TRIGGER, EVENT ON *.* TO `reader`@`%`",
            "REVOKE TRIGGER, EVENT ON `shop`.* FROM `reader`@`%`",
            "REVOKE SELECT ON `secrets`.* FROM `reader`@`%`"), true);

        assertThat(grants.hasGlobal("TRIGGER")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
        assertThat(grants.hasOn("EVENT", "shop")).isFalse();
        assertThat(grants.hasOn("SELECT", "shop")).isTrue();
        assertThat(grants.hasOn("TRIGGER", "shop_archive")).isTrue();
        assertThat(grants.hasOn("SELECT", "secrets")).isFalse();
    }

    @Test
    void aGlobalPrivilegeCountsOnASchemaAndEverywhereOnlyWithoutAPartialRevoke()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT, SHOW VIEW, TRIGGER ON *.* TO `reader`@`%`",
            "GRANT EXECUTE ON `shop`.* TO `reader`@`%`",
            "REVOKE SELECT, SHOW VIEW ON `secrets`.* FROM `reader`@`%`"), true);

        assertThat(grants.hasGlobalOn("SELECT", "shop")).isTrue();
        assertThat(grants.hasGlobalOn("SELECT", "secrets")).isFalse();
        assertThat(grants.hasGlobalOn("EXECUTE", "shop")).isFalse();
        assertThat(grants.hasGlobalEverywhere("SELECT")).isFalse();
        assertThat(grants.hasGlobalEverywhere("TRIGGER")).isTrue();
        assertThat(grants.hasGlobalEverywhere("EXECUTE")).isFalse();
    }

    @Test
    void aRevokeThatDoesNotParseKeepsAGlobalPrivilegeFromCountingOnASchemaOrEverywhere()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of("GRANT SELECT ON *.* TO `reader`@`%`", "REVOKE SELECT ON my shop.* FROM `reader`@`%`"), true);

        assertThat(grants.hasGlobal("SELECT")).isTrue();
        assertThat(grants.hasGlobalOn("SELECT", "other")).isFalse();
        assertThat(grants.hasGlobalEverywhere("SELECT")).isFalse();
    }

    @Test
    void ignoresTableAndProxyGrants()
    {
        MySqlGrants grants = MySqlGrants.parse(List.of(
            "GRANT SELECT (id), TRIGGER ON `shop`.`orders` TO `reader`@`%`",
            "GRANT PROXY ON ``@`` TO `reader`@`%`"), false);

        assertThat(grants.hasOn("TRIGGER", "shop")).isFalse();
        assertThat(grants.hasGlobal("PROXY")).isFalse();
    }
}

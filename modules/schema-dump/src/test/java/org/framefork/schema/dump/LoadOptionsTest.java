package org.framefork.schema.dump;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.regex.PatternSyntaxException;
import org.junit.jupiter.api.Test;

class LoadOptionsTest
{

    @Test
    void defaultsSelectEveryObjectOfTheConnectionsSchemasWithoutWhatExtensionsOwn()
    {
        LoadOptions options = LoadOptions.defaults();

        assertThat(options.schemas()).isEmpty();
        assertThat(options.extensionObjects()).isFalse();
        assertThat(options.selects("app", "orders")).isTrue();
        assertThat(options.kinds()).containsExactlyInAnyOrder(ObjectKind.values());
        assertThat(options.unreadableDefinitions()).isEqualTo(UnreadableDefinitionMode.FAIL);
        assertThat(options.dependencies()).isEqualTo(DependencyLoadMode.LOAD);
        assertThat(options.generatedInvisiblePrimaryKeys()).isEqualTo(GeneratedInvisiblePrimaryKeyMode.SERVER);
        assertThat(options).hasToString("LoadOptions[schemas=[], includes=[], excludes=[], extensionObjects=false, kinds=[SCHEMA, TYPE, DOMAIN, SEQUENCE, TABLE, FUNCTION,"
            + " PROCEDURE, VIEW, MATERIALIZED_VIEW, EXTENSION, FOREIGN_DATA_WRAPPER, FOREIGN_SERVER, TRIGGER, RULE, EVENT], unreadableDefinitions=FAIL, dependencies=LOAD,"
            + " generatedInvisiblePrimaryKeys=SERVER]");
    }

    @Test
    void theWarningsGoToTheListenerOrByDefaultToTheLogger()
    {
        java.util.function.Consumer<LoadWarning> listener = warning -> { };

        assertThat(LoadOptions.defaults().warnings()).isNotNull().isSameAs(LoadOptions.builder().build().warnings());
        assertThat(LoadOptions.builder().warnings(listener).build().warnings()).isSameAs(listener);
        assertThat(LoadOptions.builder().warnings(listener).build()).isEqualTo(LoadOptions.builder().warnings(listener).build())
            .hasSameHashCodeAs(LoadOptions.builder().warnings(listener).build())
            .isNotEqualTo(LoadOptions.defaults());
        assertThatThrownBy(() -> LoadOptions.builder().warnings(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LoadWarning(LoadWarning.Kind.HIDDEN_EVENT, null, null, null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LoadWarning(LoadWarning.Kind.HIDDEN_EVENT, "app", ObjectKind.EVENT, null, "hidden")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theKindsReplaceEveryKind()
    {
        assertThat(LoadOptions.builder().kinds(ObjectKind.VIEW, ObjectKind.TABLE).build().kinds()).containsExactlyInAnyOrder(ObjectKind.TABLE, ObjectKind.VIEW);
        assertThat(LoadOptions.builder().kinds(java.util.List.of()).build().kinds()).isEmpty();
        assertThatThrownBy(() -> LoadOptions.builder().kinds(ObjectKind.TABLE).build().kinds().add(ObjectKind.VIEW)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void appliesTheExcludesAfterTheIncludesToTheWholeQualifiedName()
    {
        LoadOptions options = LoadOptions.builder().includes("app\\.order.*").excludes("app\\.order_totals").build();

        assertThat(options.selects("app", "orders")).isTrue();
        assertThat(options.selects("app", "order_totals")).isFalse();
        assertThat(options.selects("app", "customers")).isFalse();
        assertThat(options.selects("other", "orders")).isFalse();
    }

    @Test
    void hasValueSemantics()
    {
        assertThat(LoadOptions.builder().schemas("app").extensionObjects(true).build()).isEqualTo(LoadOptions.builder().schemas("app").extensionObjects(true).build())
            .hasSameHashCodeAs(LoadOptions.builder().schemas("app").extensionObjects(true).build())
            .isNotEqualTo(LoadOptions.builder().schemas("app").build());
        assertThat(LoadOptions.builder().kinds(ObjectKind.TABLE).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).dependencies(DependencyLoadMode.IGNORE).build())
            .isEqualTo(LoadOptions.builder().kinds(ObjectKind.TABLE).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).dependencies(DependencyLoadMode.IGNORE).build())
            .isNotEqualTo(LoadOptions.builder().kinds(ObjectKind.TABLE).build())
            .isNotEqualTo(LoadOptions.builder().kinds(ObjectKind.TABLE).unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES).build());
        assertThat(LoadOptions.builder().generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.HIDE).build())
            .isEqualTo(LoadOptions.builder().generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.HIDE).build())
            .hasSameHashCodeAs(LoadOptions.builder().generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.HIDE).build())
            .isNotEqualTo(LoadOptions.builder().generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode.SHOW).build())
            .isNotEqualTo(LoadOptions.defaults());
    }

    @Test
    void rejectsAnInvalidPatternWhenBuilt()
    {
        assertThatThrownBy(() -> LoadOptions.builder().excludes("app\\.(").build()).isInstanceOf(PatternSyntaxException.class);
    }

    @Test
    void theBuilderRejectsNulls()
    {
        assertThatThrownBy(() -> LoadOptions.builder().schemas((String) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LoadOptions.builder().excludes(java.util.Arrays.asList("app\\.a", null))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LoadOptions.builder().kinds(java.util.Arrays.asList(ObjectKind.TABLE, null))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LoadOptions.builder().unreadableDefinitions(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LoadOptions.builder().dependencies(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LoadOptions.builder().generatedInvisiblePrimaryKeys(null)).isInstanceOf(NullPointerException.class);
    }
}

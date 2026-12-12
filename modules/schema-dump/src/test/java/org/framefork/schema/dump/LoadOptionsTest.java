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
    }
}

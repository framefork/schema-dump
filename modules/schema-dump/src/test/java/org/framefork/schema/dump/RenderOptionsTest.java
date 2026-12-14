package org.framefork.schema.dump;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RenderOptionsTest
{

    @Test
    void defaultToTheCodeAsTheDatabasePrintsItWithoutTheAutoIncrementCounter()
    {
        RenderOptions options = RenderOptions.defaults();

        assertThat(options.order()).isEqualTo(RenderOrder.LOAD);
        assertThat(options.views()).isEqualTo(CodeMode.FULL);
        assertThat(options.routines()).isEqualTo(CodeMode.FULL);
        assertThat(options.annotations()).isFalse();
        assertThat(options.columnAnnotations().test(null)).isFalse();
        assertThat(options.dependencies()).isEqualTo(DependencyRenderMode.RENDER);
        assertThat(options.stripAutoIncrement()).isTrue();
        assertThat(options.stripTableOptions()).isEmpty();
        assertThat(RenderOptions.builder().stripTableOptions(true).build().stripTableOptions()).isEqualTo(RenderOptions.SERVER_TABLE_OPTIONS);
        assertThat(RenderOptions.builder().stripTableOptions(Set.of("stats_sample_pages")).build().stripTableOptions()).containsExactly("STATS_SAMPLE_PAGES");
        assertThat(options.definer()).isEqualTo(DefinerMode.KEEP);
        assertThat(options.mysqlProcedurePlaceholderMessage()).isEqualTo("body not dumped");
        assertThat(List.of(options.fullAggregates(), options.viewOptions(), options.sequenceOptions(), options.typedTables(), options.notNullConstraints())).containsOnly(true);
        assertThat(List.of(options.sessionPreamble(), options.separateConstraints(), options.foreignTableOptions(), options.storedSqlModes(),
            options.databaseStatements())).containsOnly(true);
        assertThat(options.definerAccount()).isNull();
        assertThat(List.of(options.foreignServerOptions(), options.extensionVersions(), options.inheritedColumns(), options.systemObjects(), options.owners(), options.grants(),
            options.rowLevelSecurity(), options.sequenceValues())).containsOnly(false);
        assertThat(RenderOptions.builder().columnAnnotations(true).build().columnAnnotations().test(null)).isTrue();
        assertThat(options).hasToString("RenderOptions[order=LOAD, views=FULL, routines=FULL, annotations=false, columnAnnotations=none, dependencies=RENDER, stripAutoIncrement=true,"
            + " stripTableOptions=[], definer=KEEP, mysqlProcedurePlaceholderMessage=body not dumped, fullAggregates=true, viewOptions=true, sequenceOptions=true,"
            + " typedTables=true, notNullConstraints=true, foreignServerOptions=false, extensionVersions=false, sessionPreamble=true, separateConstraints=true,"
            + " inheritedColumns=false, foreignTableOptions=true, systemObjects=false, owners=false, grants=false, rowLevelSecurity=false, sequenceValues=false,"
            + " storedSqlModes=true, databaseStatements=true]");
    }

    @Test
    void theDefinerModeRewriteTakesTheAccount()
    {
        RenderOptions options = RenderOptions.builder().definer(DefinerMode.REWRITE, "app@%").build();

        assertThat(options.definer()).isEqualTo(DefinerMode.REWRITE);
        assertThat(options.definerAccount()).isEqualTo("app@%");
        assertThat(options.toString()).contains("definer=REWRITE app@%,");
        assertThat(RenderOptions.builder().definer(DefinerMode.REWRITE, "app@%").definer(DefinerMode.STRIP).build().definerAccount()).isNull();
        assertThatThrownBy(() -> RenderOptions.builder().definer(DefinerMode.REWRITE)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("user@host");
        assertThatThrownBy(() -> RenderOptions.builder().definer(DefinerMode.KEEP, "app@%")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RenderOptions.builder().definer(DefinerMode.REWRITE, "app")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theBuilderRejectsNulls()
    {
        assertThatThrownBy(() -> RenderOptions.builder().order(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RenderOptions.builder().views(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RenderOptions.builder().dependencies(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RenderOptions.builder().definer(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RenderOptions.builder().mysqlProcedurePlaceholderMessage(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RenderOptions.builder().columnAnnotations((java.util.function.Predicate<View>) null)).isInstanceOf(NullPointerException.class);
    }
}

package org.framefork.schema.dump.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.SchemaRenderException;
import org.framefork.schema.dump.View;
import org.framefork.schema.dump.internal.LoadEdges.ObjectStatement;
import org.junit.jupiter.api.Test;

class LoadEdgesTest
{

    private static final DataType INTEGER = new DataType("int", new ObjectName("", "int", "", "int"), false, null, null, null);
    private static final DataType TEXT = new DataType("text", new ObjectName("", "text", "", "text"), false, null, null, null);

    @Test
    void onlyForeignKeysAndTheOwnershipOfSequencesLeaveTheObjectsOwnStatementUnordered()
    {
        for (Reference.Reason reason : Reference.Reason.values()) {
            assertThat(LoadEdges.ordersObject(reason)).as(reason.name()).isEqualTo(reason != Reference.Reason.FOREIGN_KEY && reason != Reference.Reason.OWNED_BY);
        }
    }

    @Test
    void aPostgresqlReferenceNamesOneOverloadWhileAMysqlOneNamesTheRoutineByName()
    {
        Routine ofInteger = function(INTEGER);
        Routine ofText = function(TEXT);
        Reference byName = new Reference(ObjectKind.FUNCTION, ofInteger.name(), List.of(), Reference.Reason.ROUTINE_USAGE);

        assertThat(LoadEdges.Key.of(Dialect.POSTGRESQL, Reference.to(ofInteger, Reference.Reason.ROUTINE_USAGE)))
            .isEqualTo(LoadEdges.Key.of(Dialect.POSTGRESQL, ofInteger))
            .isNotEqualTo(LoadEdges.Key.of(Dialect.POSTGRESQL, ofText));
        assertThat(LoadEdges.Key.of(Dialect.POSTGRESQL, byName)).isNotEqualTo(LoadEdges.Key.of(Dialect.POSTGRESQL, ofInteger));
        assertThat(LoadEdges.Key.of(Dialect.MYSQL, byName)).isEqualTo(LoadEdges.Key.of(Dialect.MYSQL, ofInteger));
        assertThat(LoadEdges.Key.of(Dialect.MYSQL, Reference.to(ofInteger, Reference.Reason.ROUTINE_USAGE))).isEqualTo(LoadEdges.Key.of(Dialect.MYSQL, ofInteger));
    }

    @Test
    void theStatementOfAnObjectNeedsWhatItsOrderingReferencesResolveTo()
    {
        Routine function = function(INTEGER);
        View other = view("other", List.of());
        View view = view("v", List.of(
            new Reference(ObjectKind.FUNCTION, function.name(), List.of(), Reference.Reason.ROUTINE_USAGE),
            new Reference(ObjectKind.FUNCTION, function.name(), List.of(), Reference.Reason.ROUTINE_USAGE),
            new Reference(ObjectKind.VIEW, other.name(), List.of(), Reference.Reason.FOREIGN_KEY),
            new Reference(ObjectKind.VIEW, new ObjectName("app", "missing", "`app`", "`missing`"), List.of(), Reference.Reason.RELATION_USAGE)));
        RenderedObject functionStatement = RenderedObject.of(ObjectKind.FUNCTION, "app", "f", "CREATE FUNCTION `app`.`f`(a int)");

        List<RenderedObject> statements = LoadEdges.withObjectEdges(Dialect.MYSQL, List.of(
            new ObjectStatement(view, RenderedObject.view("app", "v", List.of(), "CREATE VIEW `app`.`v` AS select 1")),
            new ObjectStatement(other, RenderedObject.view("app", "other", List.of(), "CREATE VIEW `app`.`other` AS select 1")),
            new ObjectStatement(function, functionStatement)));

        assertThat(statements.getFirst().dependsOn()).containsExactly(new RenderedObject.Edge(functionStatement.id(), Reference.Reason.ROUTINE_USAGE));
        assertThat(statements.get(1).dependsOn()).isEmpty();
    }

    @Test
    void twoEqualModelObjectsStayTwoStatementsThatTheFileRefuses()
    {
        View view = view("v", List.of());
        List<RenderedObject> statements = LoadEdges.withObjectEdges(Dialect.MYSQL, List.of(
            new ObjectStatement(view, RenderedObject.view("app", "v", List.of(), "CREATE VIEW a")),
            new ObjectStatement(view, RenderedObject.view("app", "v", List.of(), "CREATE VIEW a"))));

        assertThat(statements).hasSize(2);
        assertThatThrownBy(() -> RenderedFile.join(statements, RenderOrder.LOAD))
            .isInstanceOf(SchemaRenderException.class)
            .hasMessage("The view app.v is in the file twice");
    }

    private static Routine function(DataType argument)
    {
        return new Routine(new ObjectName("app", "f", "`app`", "`f`"), Routine.Type.FUNCTION, List.of(new Routine.Parameter(new Identifier("a", "`a`"), Routine.Mode.IN, argument, null)),
            INTEGER, false, null, null, 0, null, null, null, null, null, null, false, List.of(), "SQL", null, null, null);
    }

    private static View view(String name, List<Reference> dependsOn)
    {
        return new View(new ObjectName("app", name, "`app`", "`" + name + "`"), false, List.of(), "select 1", List.of(), null, false, dependsOn, null, null, List.of(), null, null);
    }
}

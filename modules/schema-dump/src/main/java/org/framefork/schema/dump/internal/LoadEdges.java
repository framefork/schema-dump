package org.framefork.schema.dump.internal;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.DatabaseObject;
import org.framefork.schema.dump.Dialect;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.Routine;
import org.framefork.schema.dump.Rule;
import org.framefork.schema.dump.Trigger;
import org.jspecify.annotations.Nullable;

/**
 * How the edges of a model, {@link DatabaseObject#dependsOn()}, become edges between the statements of a rendered file, the same for every dialect.
 *
 * <ul>
 *   <li>Each reason either orders the object's own statement, or the statement waits for nothing because of it: see {@link #ordersObject}.</li>
 *   <li>A reference points to the object of the same {@link Key}: kind and name, and on PostgreSQL for a routine also its argument types.</li>
 * </ul>
 *
 * <p>A renderer {@link #add adds} every model object with its statement, then gives each statement the {@link #objectEdges} of its object, which
 * {@link #withObjectEdges} does in one call, and {@link #resolve resolves} the references of the statements it writes apart from their objects.
 */
public final class LoadEdges
{

    private final Dialect dialect;
    private final Map<Key, RenderedObject.Id> ids = new HashMap<>();

    public LoadEdges(Dialect dialect)
    {
        this.dialect = dialect;
    }

    /**
     * Whether an edge of the reason makes the object's own statement wait for the object it points to. A foreign key and the ownership of a sequence do
     * not: tables reference each other in cycles, and a table's column takes the next value of the sequence that it owns. A renderer satisfies them with a
     * statement of its own that needs both objects, {@link StatementKind#FOREIGN_KEY} or {@link StatementKind#SEQUENCE_OWNER}, or by a statement that
     * loads in any order, such as a MySQL foreign key with the foreign key checks off.
     */
    public static boolean ordersObject(Reference.Reason reason)
    {
        return switch (reason) {
            case FOREIGN_KEY, OWNED_BY -> false;
            case ROW_TYPE, COLUMN_TYPE, BASE_TYPE, RELATION_USAGE, ROUTINE_USAGE, TYPE_USAGE, INHERITANCE, EXTENSION_MEMBER, SERVER_USAGE, EXTENSION_OBJECT, TRIGGER_TABLE,
                TRIGGER_ORDER -> true;
        };
    }

    /**
     * The statements of the model objects, each with the {@link #objectEdges} of its object, in the same order.
     *
     * @param statements the statements as a list, not a map, so two equal model objects stay two statements, which {@link RenderedFile} refuses
     */
    public static List<RenderedObject> withObjectEdges(Dialect dialect, List<ObjectStatement> statements)
    {
        LoadEdges edges = new LoadEdges(dialect);
        statements.forEach(each -> edges.add(each.object(), each.statement()));
        return statements.stream().map(each -> each.statement().withDependsOn(edges.objectEdges(each.object()))).toList();
    }

    /**
     * A model object and its statement.
     *
     * @param object the model object
     * @param statement its statement
     */
    public record ObjectStatement(DatabaseObject object, RenderedObject statement)
    {
    }

    /** Records the statement of a model object, so references to the object resolve to it. The first statement of a {@link Key} wins. */
    public void add(DatabaseObject object, RenderedObject statement)
    {
        ids.putIfAbsent(Key.of(dialect, object), statement.id());
    }

    /** The statement of the object that the reference points to, or null when the file holds none. */
    public RenderedObject.@Nullable Id resolve(Reference reference)
    {
        return ids.get(Key.of(dialect, reference));
    }

    /** The edges of the object's own statement: those of its references that {@link #ordersObject order it} and resolve, once each. */
    public List<RenderedObject.Edge> objectEdges(DatabaseObject object)
    {
        Set<RenderedObject.Edge> result = new LinkedHashSet<>();
        for (Reference reference : object.dependsOn()) {
            RenderedObject.Id target = ordersObject(reference.reason()) ? resolve(reference) : null;
            if (target != null) {
                result.add(new RenderedObject.Edge(target, reference.reason()));
            }
        }
        return List.copyOf(result);
    }

    /**
     * What a reference points to. On PostgreSQL, overloaded routines share a name, so a routine is also told apart by its
     * {@link Routine#argumentTypes()}. MySQL has no overloads: there, as for every other kind, the kind and name decide, and the argument types of a
     * reference do not count. A trigger's or rule's name is unique only on its table, so its key holds the table too; a {@link Reference} cannot name
     * one.
     *
     * @param kind the object's kind
     * @param name the object's name
     * @param table the table of a trigger or rule, otherwise null
     * @param argumentTypes the argument types of a PostgreSQL routine, otherwise empty
     */
    public record Key(ObjectKind kind, ObjectName name, @Nullable ObjectName table, List<DataType> argumentTypes)
    {

        public Key
        {
            argumentTypes = List.copyOf(argumentTypes);
        }

        public static Key of(Dialect dialect, DatabaseObject object)
        {
            ObjectName table = switch (object) {
                case Trigger trigger -> trigger.table();
                case Rule rule -> rule.table();
                default -> null;
            };
            return new Key(object.kind(), object.name(), table, object instanceof Routine routine && overloads(dialect, object.kind()) ? routine.argumentTypes() : List.of());
        }

        public static Key of(Dialect dialect, Reference reference)
        {
            return new Key(reference.kind(), reference.name(), null, overloads(dialect, reference.kind()) ? reference.argumentTypes() : List.of());
        }

        private static boolean overloads(Dialect dialect, ObjectKind kind)
        {
            return dialect == Dialect.POSTGRESQL && (kind == ObjectKind.FUNCTION || kind == ObjectKind.PROCEDURE);
        }
    }
}

package org.framefork.schema.dump.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Collectors;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.RenderOrder;
import org.framefork.schema.dump.SchemaRenderException;

/**
 * The layout every dialect's rendered file shares, so every file has the same shape whichever dialect it was loaded from.
 *
 * <ul>
 *   <li>the statements in a {@link RenderOrder}: {@link #CANONICAL} or {@link #loadOrder};</li>
 *   <li>each object as its header lines, then its statement followed by {@code ;};</li>
 *   <li>a blank line between objects, and a line break at the end of the file.</li>
 * </ul>
 *
 * <p>For example, as the MySQL renderer writes a table and a view:
 *
 * <pre>
 * CREATE TABLE `app`.`orders` (…) ENGINE=InnoDB;
 *
 * -- @column `id` bigint unsigned NOT NULL
 * CREATE … VIEW `app`.`order_totals` AS select …;
 * </pre>
 */
public final class RenderedFile
{

    /** What ends every statement. */
    public static final String TERMINATOR = ";";

    /** What separates two objects: a blank line. */
    public static final String SEPARATOR = "\n\n";

    /**
     * {@link RenderOrder#CANONICAL}: by {@link StatementKind} in declaration order, which for model objects is that of {@link ObjectKind} (schemas, types,
     * domains, sequences, tables, functions, procedures, views, materialized views, extensions, foreign-data wrappers, foreign servers, triggers, rules),
     * then the statements of no model object (constraints, foreign keys, sequence owners, grants), then by schema, owner and name, in Unicode code point order, so the
     * order depends on no database collation.
     */
    public static final Comparator<RenderedObject> CANONICAL = Comparator.comparing(RenderedObject::kind)
        .thenComparing(RenderedObject::schema, RenderedFile::compareCodePoints)
        .thenComparing(RenderedObject::parent, RenderedFile::compareCodePoints)
        .thenComparing(RenderedObject::name, RenderedFile::compareCodePoints);

    /**
     * Of the statements whose needs the file already holds, {@link RenderOrder#LOAD} takes the first in this order: by {@link StatementKind#LOAD}, then by
     * schema, owner and name.
     */
    static final Comparator<RenderedObject> LOAD_TIES = Comparator.comparingInt((RenderedObject object) -> object.kind().loadRank())
        .thenComparing(RenderedObject::schema, RenderedFile::compareCodePoints)
        .thenComparing(RenderedObject::parent, RenderedFile::compareCodePoints)
        .thenComparing(RenderedObject::name, RenderedFile::compareCodePoints);

    private RenderedFile()
    {
    }

    /**
     * The file's content, the objects in the order, whatever order they come in.
     *
     * @return the content, or the empty string when there are no objects
     * @throws SchemaRenderException when two objects of the same kind have the same schema and name, which objects of different kinds may share, or with
     *     {@link RenderOrder#LOAD} when objects need each other in a cycle
     */
    public static String join(Collection<RenderedObject> objects, RenderOrder order)
    {
        return join(objects, order, List.of());
    }

    /**
     * The file's content, as {@link #join(Collection, RenderOrder)}, after a block of session statements, such as {@code SET search_path = …}, one per line, each
     * followed by {@code ;}, and a blank line.
     *
     * @param preamble the statements, without their terminating {@code ;}
     * @return the content, or the empty string when there are no objects, also with a preamble
     */
    public static String join(Collection<RenderedObject> objects, RenderOrder order, List<String> preamble)
    {
        return join(objects, order, preamble, List.of());
    }

    /**
     * The file's content, as {@link #join(Collection, RenderOrder, List)}, with a block of session statements at its end too, after a blank line, such as
     * MySQL's {@code SET FOREIGN_KEY_CHECKS = 1}.
     *
     * @param postamble the statements at the end, without their terminating {@code ;}
     */
    public static String join(Collection<RenderedObject> objects, RenderOrder order, List<String> preamble, List<String> postamble)
    {
        List<RenderedObject> sorted = sorted(objects, order);
        List<String> parts = new ArrayList<>(sorted.size());
        for (RenderedObject object : sorted) {
            StringBuilder part = new StringBuilder();
            for (String line : object.headerLines()) {
                part.append(line).append('\n');
            }
            part.append(object.statement()).append(TERMINATOR);
            parts.add(part.toString());
        }
        if (parts.isEmpty()) {
            return "";
        }
        String head = preamble.stream().map(statement -> statement + TERMINATOR + "\n").collect(Collectors.joining());
        String tail = postamble.stream().map(statement -> statement + TERMINATOR + "\n").collect(Collectors.joining());
        return (head.isEmpty() ? "" : head + "\n") + String.join(SEPARATOR, parts) + "\n" + (tail.isEmpty() ? "" : "\n" + tail);
    }

    /**
     * The objects in the order.
     *
     * @throws SchemaRenderException as {@link #join} does
     */
    public static List<RenderedObject> sorted(Collection<RenderedObject> objects, RenderOrder order)
    {
        Map<RenderedObject.Id, RenderedObject> byId = new LinkedHashMap<>();
        for (RenderedObject object : objects) {
            if (byId.putIfAbsent(object.id(), object) != null) {
                throw new SchemaRenderException("The " + object.id() + " is in the file twice");
            }
        }
        return switch (order) {
            case CANONICAL -> objects.stream().sorted(CANONICAL).toList();
            case LOAD -> loadOrder(byId);
        };
    }

    /**
     * {@link RenderOrder#LOAD}: every object after the objects of the file that it needs, and after the schema of the file that it is in. Of the objects
     * whose needs are already in the file, the next is the first by {@link #LOAD_TIES}, so the order is the same whatever order the objects come in.
     *
     * @throws SchemaRenderException when objects need each other in a cycle; it names one such cycle
     */
    static List<RenderedObject> loadOrder(Map<RenderedObject.Id, RenderedObject> byId)
    {
        Map<RenderedObject.Id, Set<RenderedObject.Id>> needs = new HashMap<>();
        Map<RenderedObject.Id, List<RenderedObject.Id>> neededBy = new HashMap<>();
        for (RenderedObject object : byId.values()) {
            Set<RenderedObject.Id> needed = new LinkedHashSet<>();
            if (object.kind() != StatementKind.SCHEMA) {
                needed.add(new RenderedObject.Id(ObjectKind.SCHEMA, object.schema(), object.schema()));
            }
            object.dependsOn().forEach(edge -> needed.add(edge.target()));
            needed.removeIf(id -> id.equals(object.id()) || !byId.containsKey(id));
            needs.put(object.id(), needed);
            needed.forEach(id -> neededBy.computeIfAbsent(id, ignored -> new ArrayList<>()).add(object.id()));
        }
        Map<RenderedObject.Id, Integer> waitingFor = new HashMap<>();
        PriorityQueue<RenderedObject> ready = new PriorityQueue<>(LOAD_TIES);
        for (RenderedObject object : byId.values()) {
            int count = needs.getOrDefault(object.id(), Set.of()).size();
            waitingFor.put(object.id(), count);
            if (count == 0) {
                ready.add(object);
            }
        }
        List<RenderedObject> result = new ArrayList<>(byId.size());
        while (!ready.isEmpty()) {
            RenderedObject next = ready.remove();
            result.add(next);
            for (RenderedObject.Id user : neededBy.getOrDefault(next.id(), List.of())) {
                if (waitingFor.merge(user, -1, Integer::sum) == 0) {
                    ready.add(Objects.requireNonNull(byId.get(user), "an object of the file"));
                }
            }
        }
        if (result.size() < byId.size()) {
            throw new SchemaRenderException(cycleMessage(byId, needs, waitingFor));
        }
        return result;
    }

    /**
     * One cycle among the objects that wait for others. Each of them needs another one that waits, so the walk from the first of them by {@link #LOAD_TIES},
     * always to the first object it needs that waits, comes back to an object it has seen.
     */
    private static String cycleMessage(Map<RenderedObject.Id, RenderedObject> byId, Map<RenderedObject.Id, Set<RenderedObject.Id>> needs,
        Map<RenderedObject.Id, Integer> waitingFor)
    {
        Comparator<RenderedObject.Id> ties = Comparator.comparing(id -> Objects.requireNonNull(byId.get(id), "an object of the file"), LOAD_TIES);
        RenderedObject.Id at = waitingFor.entrySet().stream().filter(entry -> entry.getValue() > 0).map(Map.Entry::getKey).min(ties).orElseThrow();
        List<RenderedObject.Id> walk = new ArrayList<>();
        while (!walk.contains(at)) {
            walk.add(at);
            at = needs.getOrDefault(at, Set.of()).stream().filter(id -> waitingFor.getOrDefault(id, 0) > 0).min(ties).orElseThrow();
        }
        List<RenderedObject.Id> cycle = new ArrayList<>(walk.subList(walk.indexOf(at), walk.size()));
        cycle.add(at);
        return "The objects of the file need each other in a cycle, which the render order load cannot write: "
            + cycle.stream().map(RenderedObject.Id::toString).collect(Collectors.joining(", which needs the ", "the ", ""))
            + ". Leave one of them out of the load, with the excludes or the kinds";
    }

    /** Compares by Unicode code point, where {@link String#compareTo} compares UTF-16 units, which orders some characters differently. */
    static int compareCodePoints(String left, String right)
    {
        int i = 0;
        int j = 0;
        while (i < left.length() && j < right.length()) {
            int a = left.codePointAt(i);
            int b = right.codePointAt(j);
            if (a != b) {
                return Integer.compare(a, b);
            }
            i += Character.charCount(a);
            j += Character.charCount(b);
        }
        return Integer.compare(left.length() - i, right.length() - j);
    }

}

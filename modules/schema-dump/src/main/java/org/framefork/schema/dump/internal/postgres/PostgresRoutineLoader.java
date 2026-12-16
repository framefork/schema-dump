package org.framefork.schema.dump.internal.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.framefork.schema.dump.DataType;
import org.framefork.schema.dump.Identifier;
import org.framefork.schema.dump.LoadOptions;
import org.framefork.schema.dump.ObjectKind;
import org.framefork.schema.dump.ObjectName;
import org.framefork.schema.dump.Reference;
import org.framefork.schema.dump.Routine;
import org.jspecify.annotations.Nullable;

/**
 * The functions, procedures and aggregates' part of {@link PostgresLoader}.
 *
 * <p>The signature comes from {@code pg_proc}, besides the definition that {@code pg_get_functiondef} prints, which leaves out the schema of a type that is on
 * the {@code search_path}.
 */
final class PostgresRoutineLoader
{

    /**
     * All routines, also the constructor functions that PostgreSQL creates with a range type, with the order of their OIDs as text and, as
     * {@code argument_order}, the order of the text of their arguments. {@code row_relation} is the table, view or composite type whose rows a function returns.
     */
    private static final String ROUTINES = """
        SELECT p.oid, n.nspname AS object_schema, p.proname AS object_name, quote_ident(n.nspname) AS object_quoted_schema, quote_ident(p.proname) AS object_quoted_name,
            obj_description(p.oid, 'pg_proc') AS comment, p.prokind, p.proretset, p.prorettype,
            row_number() OVER (ORDER BY nameconcatoid(p.proname, p.oid)) AS position, row_number() OVER (ORDER BY pg_get_function_arguments(p.oid)) AS argument_order,
            EXISTS (
                SELECT FROM pg_depend d
                WHERE d.classid = 'pg_proc'::regclass AND d.objid = p.oid AND d.refclassid = 'pg_type'::regclass AND d.deptype = 'i'
            ) AS of_range_type,
            p.prorettype = 'trigger'::regtype AS is_trigger,
            CASE WHEN p.proretset AND NOT coalesce(p.proargmodes && '{o,t}', false) AND c.relkind IN ('r', 'p', 'f', 'v', 'c') THEN c.oid ELSE 0 END AS row_relation,
            sn.nspname AS state_function_schema, s.proname AS state_function_name,
            quote_ident(sn.nspname) AS state_function_quoted_schema, quote_ident(s.proname) AS state_function_quoted_name, a.aggtranstype,
            fn.nspname AS final_function_schema, f.proname AS final_function_name,
            quote_ident(fn.nspname) AS final_function_quoted_schema, quote_ident(f.proname) AS final_function_quoted_name, a.agginitval,
            a.aggkind, a.aggnumdirectargs, a.aggtransspace, a.aggfinalextra, a.aggfinalmodify, a.aggmtranstype, a.aggmtransspace, a.aggmfinalextra, a.aggmfinalmodify,
            a.aggminitval, p.proparallel,
            cfn.nspname AS combine_function_schema, cf.proname AS combine_function_name, quote_ident(cfn.nspname) AS combine_function_quoted_schema, quote_ident(cf.proname) AS combine_function_quoted_name,
            sfn.nspname AS serial_function_schema, sf.proname AS serial_function_name, quote_ident(sfn.nspname) AS serial_function_quoted_schema, quote_ident(sf.proname) AS serial_function_quoted_name,
            dfn.nspname AS deserial_function_schema, df.proname AS deserial_function_name, quote_ident(dfn.nspname) AS deserial_function_quoted_schema, quote_ident(df.proname) AS deserial_function_quoted_name,
            mfn.nspname AS moving_state_function_schema, mf.proname AS moving_state_function_name,
                quote_ident(mfn.nspname) AS moving_state_function_quoted_schema, quote_ident(mf.proname) AS moving_state_function_quoted_name,
            mvn.nspname AS moving_inverse_function_schema, mi.proname AS moving_inverse_function_name,
                quote_ident(mvn.nspname) AS moving_inverse_function_quoted_schema, quote_ident(mi.proname) AS moving_inverse_function_quoted_name,
            mffn.nspname AS moving_final_function_schema, mff.proname AS moving_final_function_name,
                quote_ident(mffn.nspname) AS moving_final_function_quoted_schema, quote_ident(mff.proname) AS moving_final_function_quoted_name,
            son.nspname AS sort_operator_schema, so.oprname AS sort_operator_name, quote_ident(son.nspname) AS sort_operator_quoted_schema, so.oprname AS sort_operator_quoted_name
        FROM pg_proc p
        JOIN pg_namespace n ON n.oid = p.pronamespace
        JOIN pg_type t ON t.oid = p.prorettype
        LEFT JOIN pg_class c ON c.oid = t.typrelid
        LEFT JOIN pg_aggregate a ON a.aggfnoid = p.oid
        LEFT JOIN pg_proc s ON s.oid = a.aggtransfn
        LEFT JOIN pg_namespace sn ON sn.oid = s.pronamespace
        LEFT JOIN pg_proc f ON f.oid = a.aggfinalfn
        LEFT JOIN pg_namespace fn ON fn.oid = f.pronamespace
        LEFT JOIN pg_proc cf ON cf.oid = a.aggcombinefn
        LEFT JOIN pg_namespace cfn ON cfn.oid = cf.pronamespace
        LEFT JOIN pg_proc sf ON sf.oid = a.aggserialfn
        LEFT JOIN pg_namespace sfn ON sfn.oid = sf.pronamespace
        LEFT JOIN pg_proc df ON df.oid = a.aggdeserialfn
        LEFT JOIN pg_namespace dfn ON dfn.oid = df.pronamespace
        LEFT JOIN pg_proc mf ON mf.oid = a.aggmtransfn
        LEFT JOIN pg_namespace mfn ON mfn.oid = mf.pronamespace
        LEFT JOIN pg_proc mi ON mi.oid = a.aggminvtransfn
        LEFT JOIN pg_namespace mvn ON mvn.oid = mi.pronamespace
        LEFT JOIN pg_proc mff ON mff.oid = a.aggmfinalfn
        LEFT JOIN pg_namespace mffn ON mffn.oid = mff.pronamespace
        LEFT JOIN pg_operator so ON so.oid = a.aggsortop
        LEFT JOIN pg_namespace son ON son.oid = so.oprnamespace
        WHERE n.nspname = ANY (?)
        """;

    private static final String PARAMETERS = """
        SELECT p.oid, nullif(p.proargnames[u.position::int], '') AS name, quote_ident(nullif(p.proargnames[u.position::int], '')) AS name_quoted,
            coalesce(p.proargmodes[u.position::int], 'i') AS mode, u.type, pg_get_function_arg_default(p.oid, u.position::int) AS default_value
        FROM pg_proc p
        CROSS JOIN LATERAL unnest(coalesce(p.proallargtypes, p.proargtypes::oid[])) WITH ORDINALITY AS u (type, position)
        WHERE p.oid = ANY (?)
        ORDER BY p.oid, u.position
        """;

    private static final String DEFINITIONS = """
        SELECT oid, pg_get_functiondef(oid) AS definition, pg_get_function_arguments(oid) AS arguments, pg_get_function_result(oid) AS result,
            pg_get_function_sqlbody(oid) AS sql_body
        FROM pg_proc
        WHERE oid = ANY (?)
        """;

    private PostgresRoutineLoader()
    {
    }

    /**
     * A routine as the query finds it.
     *
     * @param position its place in the order of the OIDs as text
     * @param argumentOrder its place in the order of the text of the arguments
     * @param ofRangeType whether PostgreSQL created it with a range type
     * @param rowRelation the OID of the table, view or composite type that it returns rows of, or 0
     */
    record RoutineRow(long oid, ObjectName name, @Nullable String comment, String kind, boolean returnsSet, long returnType, int position, int argumentOrder, boolean ofRangeType,
        boolean trigger, long rowRelation, @Nullable AggregateRow aggregate, @Nullable Integer overload)
    {

        RoutineRow numbered(@Nullable Integer number)
        {
            return new RoutineRow(oid, name, comment, kind, returnsSet, returnType, position, argumentOrder, ofRangeType, trigger, rowRelation, aggregate, number);
        }

        PostgresName key()
        {
            return new PostgresName(name.schema(), name.name());
        }
    }

    record AggregateRow(ObjectName stateFunction, long stateType, @Nullable ObjectName finalFunction, @Nullable String initialValue, Routine.Aggregate.Kind kind,
        int directArguments, int stateSpace, boolean finalExtra, Routine.Aggregate.Modify finalModify, @Nullable ObjectName combineFunction,
        @Nullable ObjectName serialFunction, @Nullable ObjectName deserialFunction, @Nullable ObjectName movingStateFunction, @Nullable ObjectName movingInverseFunction,
        long movingStateType, int movingStateSpace, @Nullable ObjectName movingFinalFunction, boolean movingFinalExtra, Routine.Aggregate.Modify movingFinalModify,
        @Nullable String movingInitialValue, @Nullable ObjectName sortOperator, Routine.Aggregate.Parallel parallel)
    {
    }

    private record ParameterRow(@Nullable String name, @Nullable String quoted, String mode, long type, @Nullable String defaultValue)
    {
    }

    /**
     * The routines the options select, without the ones PostgreSQL creates with range types. Their overload numbers count the routines that are left out too:
     * the ones of range types and of extensions, and the ones the patterns do not select. Only a trigger function of an extension does not count.
     */
    static List<RoutineRow> routines(PostgresCatalog catalog, List<String> schemas, LoadOptions options, PostgresExtensionObjects leftOut) throws SQLException
    {
        List<RoutineRow> counted = catalog.inSchemas(ROUTINES, schemas, PostgresRoutineLoader::routineRow).stream()
            .filter(found -> !(found.trigger() && leftOut.routines().contains(found.oid())))
            .sorted(Comparator.comparingInt(RoutineRow::position)).toList();
        List<RoutineRow> selected = counted.stream()
            .filter(found -> !found.ofRangeType() && !leftOut.routines().contains(found.oid()) && options.selects(found.name().schema(), found.name().name())
                && options.kinds().contains(routineType(found.kind()) == Routine.Type.PROCEDURE ? ObjectKind.PROCEDURE : ObjectKind.FUNCTION))
            .toList();
        Map<PostgresName, List<RoutineRow>> overloads = counted.stream().collect(Collectors.groupingBy(RoutineRow::key));
        List<RoutineRow> result = new ArrayList<>();
        for (RoutineRow found : selected) {
            List<RoutineRow> ofName = Objects.requireNonNull(overloads.get(found.key()), "the routine itself");
            result.add(found.numbered(ofName.size() > 1 ? ofName.indexOf(found) + 1 : null));
        }
        return result;
    }

    private static RoutineRow routineRow(ResultSet row) throws SQLException
    {
        ObjectName stateFunction = PostgresRows.nullableObjectName(row, "state_function");
        AggregateRow aggregate = stateFunction == null ? null : new AggregateRow(stateFunction, row.getLong("aggtranstype"), PostgresRows.nullableObjectName(row, "final_function"),
            row.getString("agginitval"), aggregateKind(row.getString("aggkind")), row.getInt("aggnumdirectargs"), row.getInt("aggtransspace"), row.getBoolean("aggfinalextra"),
            modify(row.getString("aggfinalmodify")), PostgresRows.nullableObjectName(row, "combine_function"), PostgresRows.nullableObjectName(row, "serial_function"),
            PostgresRows.nullableObjectName(row, "deserial_function"), PostgresRows.nullableObjectName(row, "moving_state_function"),
            PostgresRows.nullableObjectName(row, "moving_inverse_function"), row.getLong("aggmtranstype"), row.getInt("aggmtransspace"),
            PostgresRows.nullableObjectName(row, "moving_final_function"), row.getBoolean("aggmfinalextra"), modify(row.getString("aggmfinalmodify")), row.getString("aggminitval"),
            PostgresRows.nullableObjectName(row, "sort_operator"), parallel(row.getString("proparallel")));
        return new RoutineRow(row.getLong("oid"), PostgresRows.objectName(row, "object"), row.getString("comment"), row.getString("prokind"), row.getBoolean("proretset"),
            row.getLong("prorettype"), row.getInt("position"), row.getInt("argument_order"), row.getBoolean("of_range_type"), row.getBoolean("is_trigger"), row.getLong("row_relation"),
            aggregate, null);
    }

    /**
     * The model of the routines.
     *
     * @param rowTypes the references to the loaded tables, views and composite types, by the OIDs of their relations
     */
    static List<Routine> objects(PostgresCatalog catalog, List<RoutineRow> routines, Map<Long, Reference> rowTypes) throws SQLException
    {
        List<Long> oids = routines.stream().map(RoutineRow::oid).toList();
        Map<Long, List<ParameterRow>> parameters = catalog.byOid(PARAMETERS, oids,
            row -> new ParameterRow(row.getString("name"), row.getString("name_quoted"), row.getString("mode"), row.getLong("type"), row.getString("default_value")));
        Set<Long> typeOids = new HashSet<>();
        parameters.values().forEach(list -> list.forEach(parameter -> typeOids.add(parameter.type())));
        for (RoutineRow routine : routines) {
            typeOids.add(routine.returnType());
            if (routine.aggregate() != null) {
                typeOids.add(routine.aggregate().stateType());
                if (routine.aggregate().movingStateType() != 0) {
                    typeOids.add(routine.aggregate().movingStateType());
                }
            }
        }
        Map<Long, DataType> types = PostgresTypeLoader.dataTypes(catalog, typeOids);
        Map<Long, List<Definition>> definitions = catalog.byOid(DEFINITIONS, routines.stream().filter(routine -> routine.aggregate() == null).map(RoutineRow::oid).toList(),
            row -> new Definition(row.getString("definition"), row.getString("arguments"), row.getString("result"), row.getString("sql_body")));

        List<Routine> result = new ArrayList<>();
        for (RoutineRow routine : routines) {
            List<Routine.Parameter> ofRoutine = parameters.getOrDefault(routine.oid(), List.of()).stream().map(parameter -> new Routine.Parameter(
                parameter.name() == null ? null : new Identifier(parameter.name(), Objects.requireNonNull(parameter.quoted())), mode(parameter.mode()),
                type(types, parameter.type()), parameter.defaultValue())).toList();
            AggregateRow aggregate = routine.aggregate();
            Definition definition = definitions.containsKey(routine.oid()) ? definitions.get(routine.oid()).getFirst() : null;
            Reference rowType = routine.rowRelation() == 0 ? null : Objects.requireNonNull(rowTypes.get(routine.rowRelation()), "the relation whose rows a function returns");
            result.add(new Routine(routine.name(), routineType(routine.kind()), ofRoutine, type(types, routine.returnType()), routine.returnsSet(),
                rowType == null ? null : rowType.name(), routine.overload(), routine.argumentOrder(),
                aggregate == null ? null : aggregate(aggregate, types),
                definition == null ? null : definition.text(), definition == null ? null : definition.arguments(), definition == null ? null : definition.result(),
                definition == null ? null : definition.sqlBody(), routine.comment(), false, rowType == null ? List.of() : List.of(rowType), null, null, null, null));
        }
        return result;
    }

    private static Routine.Aggregate aggregate(AggregateRow aggregate, Map<Long, DataType> types)
    {
        ObjectName movingState = aggregate.movingStateFunction();
        Routine.Aggregate.Moving moving = movingState == null ? null : new Routine.Aggregate.Moving(movingState,
            Objects.requireNonNull(aggregate.movingInverseFunction(), "the inverse function of a moving aggregate"), type(types, aggregate.movingStateType()),
            aggregate.movingStateSpace(), aggregate.movingFinalFunction(), aggregate.movingFinalExtra(), aggregate.movingFinalModify(), aggregate.movingInitialValue());
        return new Routine.Aggregate(aggregate.stateFunction(), type(types, aggregate.stateType()), aggregate.finalFunction(), aggregate.initialValue(), aggregate.kind(),
            aggregate.directArguments(), aggregate.stateSpace(), aggregate.finalExtra(), aggregate.finalModify(), aggregate.combineFunction(), aggregate.serialFunction(),
            aggregate.deserialFunction(), moving, aggregate.sortOperator(), aggregate.parallel());
    }

    /** @param kind the letter of {@code pg_aggregate.aggkind} */
    private static Routine.Aggregate.Kind aggregateKind(String kind)
    {
        return switch (kind) {
            case "o" -> Routine.Aggregate.Kind.ORDERED_SET;
            case "h" -> Routine.Aggregate.Kind.HYPOTHETICAL;
            default -> Routine.Aggregate.Kind.NORMAL;
        };
    }

    /** @param modify the letter of {@code pg_aggregate.aggfinalmodify} */
    private static Routine.Aggregate.Modify modify(String modify)
    {
        return switch (modify) {
            case "s" -> Routine.Aggregate.Modify.SHAREABLE;
            case "w" -> Routine.Aggregate.Modify.READ_WRITE;
            default -> Routine.Aggregate.Modify.READ_ONLY;
        };
    }

    /** @param parallel the letter of {@code pg_proc.proparallel} */
    private static Routine.Aggregate.Parallel parallel(String parallel)
    {
        return switch (parallel) {
            case "s" -> Routine.Aggregate.Parallel.SAFE;
            case "r" -> Routine.Aggregate.Parallel.RESTRICTED;
            default -> Routine.Aggregate.Parallel.UNSAFE;
        };
    }

    private record Definition(String text, String arguments, @Nullable String result, @Nullable String sqlBody)
    {
    }

    private static DataType type(Map<Long, DataType> types, long oid)
    {
        return Objects.requireNonNull(types.get(oid), "a type of a routine");
    }

    private static Routine.Type routineType(String kind)
    {
        return switch (kind) {
            case "a" -> Routine.Type.AGGREGATE;
            case "p" -> Routine.Type.PROCEDURE;
            default -> Routine.Type.FUNCTION;
        };
    }

    /** @param mode the letter of {@code pg_proc.proargmodes} */
    private static Routine.Mode mode(String mode)
    {
        return switch (mode) {
            case "o" -> Routine.Mode.OUT;
            case "b" -> Routine.Mode.INOUT;
            case "v" -> Routine.Mode.VARIADIC;
            case "t" -> Routine.Mode.TABLE;
            default -> Routine.Mode.IN;
        };
    }
}

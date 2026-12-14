package org.framefork.schema.dump;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A function, procedure or aggregate.
 *
 * @param name the routine's schema and name, which overloads share
 * @param type what kind of routine it is
 * @param parameters its parameters, in their order, also the output ones and the columns of {@code RETURNS TABLE}
 * @param returnType what it returns, or the type of each row when it returns a set; {@code void} for a procedure on PostgreSQL, null for one on MySQL,
 *     which has no such type
 * @param returnsSet whether it returns a set of rows or values
 * @param rowType the table, view or composite type whose rows it returns, or null when it returns none
 * @param overload its number among the routines of its schema and name, counted from 1 in the order of their OIDs as text, or null when it is the only
 *     one. The routines that the load options leave out count too.
 * @param argumentOrder its place, counted from 1, among the routines of the loaded schemas when the database sorts them by the text of their arguments in its
 *     collation; 0 on MySQL, which has no overloads
 * @param aggregate what makes up an aggregate, or null for any other routine
 * @param definition the whole {@code CREATE} statement as the database prints it, or null for an aggregate or when the loader could not read it. On MySQL,
 *     the statement {@code SHOW CREATE} prints, untouched, in the routine's {@link #sqlMode()}.
 * @param definitionArguments the arguments as {@link #definition()} has them, or null with it
 * @param definitionResult the result as {@link #definition()} has it, or null for a procedure or with the definition
 * @param sqlBody the body of a routine written in SQL that the database keeps parsed, as it prints it, or null
 * @param comment its comment, or null
 * @param dependency see {@link DatabaseObject#dependency()}
 * @param dependsOn see {@link DatabaseObject#dependsOn()}
 * @param language the language a MySQL routine is written in, such as {@code SQL} or {@code JAVASCRIPT}; null on PostgreSQL
 * @param sqlMode the SQL mode a MySQL routine was created in, as {@code SHOW CREATE} prints it, or null with the definition and on PostgreSQL
 * @param access the owner and privileges on PostgreSQL, see {@link Access}; null on MySQL and for a model built without them
 * @param definer the account a MySQL routine runs as, as {@code user@host} the way {@code information_schema.ROUTINES} prints it; null on PostgreSQL
 */
public record Routine(ObjectName name, Type type, List<Parameter> parameters, @Nullable DataType returnType, boolean returnsSet, @Nullable ObjectName rowType,
    @Nullable Integer overload, int argumentOrder, @Nullable Aggregate aggregate, @Nullable String definition, @Nullable String definitionArguments,
    @Nullable String definitionResult, @Nullable String sqlBody, @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable String language,
    @Nullable String sqlMode, @Nullable Access access, @Nullable String definer) implements DatabaseObject
{

    /** Without the definer. */
    public Routine(ObjectName name, Type type, List<Parameter> parameters, @Nullable DataType returnType, boolean returnsSet, @Nullable ObjectName rowType, @Nullable Integer overload,
        int argumentOrder, @Nullable Aggregate aggregate, @Nullable String definition, @Nullable String definitionArguments, @Nullable String definitionResult, @Nullable String sqlBody,
        @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable String language, @Nullable String sqlMode, @Nullable Access access)
    {
        this(name, type, parameters, returnType, returnsSet, rowType, overload, argumentOrder, aggregate, definition, definitionArguments, definitionResult, sqlBody, comment, dependency, dependsOn,
            language, sqlMode, access, null);
    }

    /** Without access. */
    public Routine(ObjectName name, Type type, List<Parameter> parameters, @Nullable DataType returnType, boolean returnsSet, @Nullable ObjectName rowType, @Nullable Integer overload,
        int argumentOrder, @Nullable Aggregate aggregate, @Nullable String definition, @Nullable String definitionArguments, @Nullable String definitionResult, @Nullable String sqlBody,
        @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable String language, @Nullable String sqlMode)
    {
        this(name, type, parameters, returnType, returnsSet, rowType, overload, argumentOrder, aggregate, definition, definitionArguments, definitionResult, sqlBody, comment, dependency, dependsOn,
            language, sqlMode, null);
    }

    public Routine
    {
        parameters = List.copyOf(parameters);
        dependsOn = List.copyOf(dependsOn);
    }

    @Override
    public ObjectKind kind()
    {
        return type == Type.PROCEDURE ? ObjectKind.PROCEDURE : ObjectKind.FUNCTION;
    }

    @Override
    public boolean definitionReadable()
    {
        return aggregate != null || definition != null;
    }

    /** The types of the parameters that a call passes, in their order, which tell the routine apart from others of its name. */
    public List<DataType> argumentTypes()
    {
        return parameters.stream().filter(parameter -> parameter.mode().isInput()).map(Parameter::type).toList();
    }

    /** What kind of routine a routine is. A window function is a {@link #FUNCTION}. */
    public enum Type
    {
        FUNCTION,
        PROCEDURE,
        AGGREGATE,
    }

    /**
     * A parameter of a routine.
     *
     * @param name its name, or null when it has none
     * @param mode how the routine passes it
     * @param type its type
     * @param defaultValue its default as the database prints it, or null
     */
    public record Parameter(@Nullable Identifier name, Mode mode, DataType type, @Nullable String defaultValue)
    {
    }

    /** How a routine passes a parameter. */
    public enum Mode
    {
        IN,
        OUT,
        INOUT,
        VARIADIC,
        /** A column of {@code RETURNS TABLE}. */
        TABLE,
        ;

        /** Whether a call passes the parameter. */
        public boolean isInput()
        {
            return this == IN || this == INOUT || this == VARIADIC;
        }
    }

    /**
     * What makes up an aggregate: every option of PostgreSQL's {@code CREATE AGGREGATE}.
     *
     * @param stateFunction the function that adds a row to the state
     * @param stateType the type of the state
     * @param finalFunction the function that turns the state into the result, or null
     * @param initialValue the initial state as the database stores its text, or null
     * @param kind whether it is an ordinary, ordered-set or hypothetical-set aggregate
     * @param directArguments how many of the arguments of an ordered-set aggregate are direct ones, which come before its {@code ORDER BY}; 0 otherwise
     * @param stateSpace the average size of the state in bytes that the planner assumes, or 0 for its own estimate
     * @param finalExtra whether the final function takes extra arguments for the aggregated ones ({@code FINALFUNC_EXTRA})
     * @param finalModify whether the final function changes the state
     * @param combineFunction the function that combines two states, or null
     * @param serialFunction the function that serializes the state, or null
     * @param deserialFunction the function that deserializes the state, or null
     * @param moving the moving-aggregate mode, or null when it has none
     * @param sortOperator the operator whose order makes the aggregate a minimum or maximum, or null
     * @param parallel whether the aggregate is safe to run in parallel
     */
    public record Aggregate(ObjectName stateFunction, DataType stateType, @Nullable ObjectName finalFunction, @Nullable String initialValue, Kind kind, int directArguments,
        int stateSpace, boolean finalExtra, Modify finalModify, @Nullable ObjectName combineFunction, @Nullable ObjectName serialFunction, @Nullable ObjectName deserialFunction,
        @Nullable Moving moving, @Nullable ObjectName sortOperator, Parallel parallel)
    {

        /** An ordinary aggregate with no other options. */
        public Aggregate(ObjectName stateFunction, DataType stateType, @Nullable ObjectName finalFunction, @Nullable String initialValue)
        {
            this(stateFunction, stateType, finalFunction, initialValue, Kind.NORMAL, 0, 0, false, Modify.READ_ONLY, null, null, null, null, null, Parallel.UNSAFE);
        }

        /** What kind of aggregate an aggregate is. */
        public enum Kind
        {
            NORMAL,
            ORDERED_SET,
            HYPOTHETICAL,
        }

        /** Whether the final function of an aggregate changes the state. */
        public enum Modify
        {
            READ_ONLY,
            SHAREABLE,
            READ_WRITE,
        }

        /** Whether a routine is safe to run in parallel. */
        public enum Parallel
        {
            UNSAFE,
            RESTRICTED,
            SAFE,
        }

        /**
         * The moving-aggregate mode of an aggregate, for window frames that move.
         *
         * @param stateFunction the function that adds a row to the state
         * @param inverseFunction the function that removes a row from the state
         * @param stateType the type of the state
         * @param stateSpace the average size of the state in bytes, or 0
         * @param finalFunction the function that turns the state into the result, or null
         * @param finalExtra whether the final function takes extra arguments
         * @param finalModify whether the final function changes the state
         * @param initialValue the initial state as the database stores its text, or null
         */
        public record Moving(ObjectName stateFunction, ObjectName inverseFunction, DataType stateType, int stateSpace, @Nullable ObjectName finalFunction, boolean finalExtra,
            Modify finalModify, @Nullable String initialValue)
        {
        }
    }
}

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
 */
public record Routine(ObjectName name, Type type, List<Parameter> parameters, @Nullable DataType returnType, boolean returnsSet, @Nullable ObjectName rowType,
    @Nullable Integer overload, int argumentOrder, @Nullable Aggregate aggregate, @Nullable String definition, @Nullable String definitionArguments,
    @Nullable String definitionResult, @Nullable String sqlBody, @Nullable String comment, boolean dependency, List<Reference> dependsOn, @Nullable String language,
    @Nullable String sqlMode) implements DatabaseObject
{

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
     * What makes up an aggregate.
     *
     * @param stateFunction the function that adds a row to the state
     * @param stateType the type of the state
     * @param finalFunction the function that turns the state into the result, or null
     * @param initialValue the initial state as the database stores its text, or null
     */
    public record Aggregate(ObjectName stateFunction, DataType stateType, @Nullable ObjectName finalFunction, @Nullable String initialValue)
    {
    }
}

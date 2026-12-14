package org.framefork.schema.dump;

import java.io.Serial;
import java.util.List;

/**
 * {@link SchemaRenderer} cannot write a file of the model with the options: the options ask for something that the model does not hold, or the model holds
 * something that the file cannot state. The message names the objects and what to change.
 *
 * <p>It extends {@link IllegalArgumentException}, so code that catches that one catches this one too.
 */
public final class SchemaRenderException extends IllegalArgumentException
{

    @Serial
    private static final long serialVersionUID = 1L;

    /** Not serialized: the model's objects are not serializable. */
    private final transient List<MissingDependency> missingDependencies;

    public SchemaRenderException(String message)
    {
        this(message, List.of());
    }

    public SchemaRenderException(String message, Throwable cause)
    {
        super(message, cause);
        this.missingDependencies = List.of();
    }

    /** @param missingDependencies the edges that made the render fail, see {@link #missingDependencies()} */
    public SchemaRenderException(String message, List<MissingDependency> missingDependencies)
    {
        super(message);
        this.missingDependencies = List.copyOf(missingDependencies);
    }

    /**
     * The edges of {@link DatabaseObject#dependsOn()} that made the render fail, one per object and reference, so a caller can print a line per edge. It
     * holds them when a reference points to no object of the model, or when the dependency mode is {@link DependencyRenderMode#FAIL} and a rendered object
     * needs an object that the file does not hold as a selected one. It is empty for every other failure, and after the exception was deserialized.
     *
     * <p>A PostgreSQL range type that the file needs only for its multirange type is no edge of the model: the message names it, this list does not.
     */
    public List<MissingDependency> missingDependencies()
    {
        return missingDependencies == null ? List.of() : missingDependencies;
    }

    /**
     * An edge that the file cannot satisfy.
     *
     * @param object the object of the model that needs the other one
     * @param reference the edge of {@code object}'s {@link DatabaseObject#dependsOn()} to the object that the file does not hold
     */
    public record MissingDependency(DatabaseObject object, Reference reference)
    {
    }
}

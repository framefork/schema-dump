package org.framefork.schema.dump;

/**
 * What {@link SchemaRenderer} does with the dependency objects: the objects that a rendered object needs, along {@link DatabaseObject#dependsOn()}, and that
 * the file does not hold as selected ones. They are the objects the model marks as {@link DatabaseObject#dependency()}, and the selected ones that the
 * options leave out, such as the views a rendered function returns the rows of, when the view mode is {@link CodeMode#NONE}.
 *
 * <p>A MySQL model holds no dependencies between objects, so on MySQL every mode gives the same file.
 */
public enum DependencyRenderMode
{

    /** The file holds them, with only what the objects that need them use, and with {@code @not-generated} when {@link RenderOptions#annotations()} is on. */
    RENDER,

    /** The file leaves them out, so it does not load without them. */
    SKIP,

    /**
     * The renderer fails when there is any, and names each with the objects that need it. The {@link SchemaRenderException} holds the edges to them in
     * {@link SchemaRenderException#missingDependencies()}.
     */
    FAIL,
}

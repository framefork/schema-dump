package org.framefork.schema.dump;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.framefork.schema.dump.internal.mysql.MySqlRenderer;
import org.framefork.schema.dump.internal.postgres.PostgresRenderer;

/**
 * Writes a {@link SchemaModel} as an SQL file. The {@link RenderOptions} make every choice about the file. The output is deterministic: the same model and
 * options give the same bytes.
 *
 * <p>The file holds one statement per object, with the comment lines above it that carry what SQL cannot state, see
 * {@link org.framefork.schema.dump.format.Annotations}. The objects come in the {@link RenderOrder} of {@link RenderOptions#order()}. A blank line separates
 * them, and a line break ends the file.
 *
 * <p>A PostgreSQL sequence that a serial column names, {@code <table>_<column>_seq}, is in the file only when every table and view of the model with such a
 * column is a selected one that the file holds; otherwise the file leaves it out, as it goes with its column.
 */
public final class SchemaRenderer
{

    private SchemaRenderer()
    {
    }

    /**
     * The file's content, or the empty string when the model holds nothing to render.
     *
     * @throws SchemaRenderException when the options and the model do not make a file, such as the view mode {@link CodeMode#FULL} for a view whose
     *     definition the model does not hold, the view mode {@link CodeMode#SIGNATURES} for a MySQL view without column annotations, the dependency mode
     *     {@link DependencyRenderMode#FAIL} when a rendered object needs a dependency object, or the order {@link RenderOrder#LOAD} when the objects of the
     *     file need each other in a cycle; the message says which object and what to change, and {@link SchemaRenderException#missingDependencies()} holds
     *     the edges that are not satisfied
     */
    public static String render(SchemaModel model, RenderOptions options)
    {
        return switch (model.dialect()) {
            case MYSQL -> MySqlRenderer.render(model, options);
            case POSTGRESQL -> PostgresRenderer.render(model, options);
        };
    }

    /**
     * Writes {@link #render(SchemaModel, RenderOptions)} into {@code file}, through a sibling {@code .<name>.partial} file moved over it once complete, so a
     * failed render never leaves half a file and never touches the existing one. Missing parent directories are created.
     */
    public static void render(SchemaModel model, RenderOptions options, Path file) throws IOException
    {
        String content = render(model, options);
        Path target = file.toAbsolutePath();
        Path partial = target.resolveSibling("." + target.getFileName() + ".partial");
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            Files.writeString(partial, content, StandardCharsets.UTF_8);
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(partial);
        }
    }
}

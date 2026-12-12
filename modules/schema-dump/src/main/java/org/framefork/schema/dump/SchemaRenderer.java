package org.framefork.schema.dump;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.framefork.schema.dump.internal.postgres.PostgresRenderer;

/**
 * Writes a {@link SchemaModel} as an SQL file. The {@link RenderOptions} make every choice about the file. The output is deterministic: the same model and
 * options give the same bytes.
 *
 * <p>The file holds one statement per object, with the comment lines above it that carry what SQL cannot state, see
 * {@link org.framefork.schema.dump.format.Annotations}. The objects come by kind (schemas, types, domains, sequences, tables, functions, procedures,
 * views, materialized views), then by schema, then by name, in Unicode code point order. A blank line separates them, and a line break ends the file.
 */
public final class SchemaRenderer
{

    private SchemaRenderer()
    {
    }

    /** The file's content, or the empty string when the model holds nothing to render. */
    public static String render(SchemaModel model, RenderOptions options)
    {
        return switch (model.dialect()) {
            case POSTGRESQL -> PostgresRenderer.render(model, options);
            case MYSQL -> throw new UnsupportedOperationException("The renderer writes PostgreSQL models only");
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

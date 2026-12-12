package org.framefork.schema.dump.postgres.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The expected dumps of one image, as files {@code <fixture>/<options id>.sql} in the directory {@code golden/<image tag>} of the test resources. A dump
 * must equal its file byte for byte. With the system property {@code golden.update=true}, the test writes the dumps into the files instead, and deletes
 * the files that no case dumps any more.
 */
final class GoldenFiles
{

    private final Path directory;
    private final boolean update;

    /** @param imageTag the tag of the image, such as {@code 18.7}, which names the directory of its files */
    GoldenFiles(String imageTag)
    {
        this.directory = Path.of(Objects.requireNonNull(System.getProperty("golden.dir"), "the system property golden.dir")).resolve(imageTag);
        this.update = Boolean.getBoolean("golden.update");
    }

    /** The file of a case, relative to the image's directory. */
    static String fileName(String fixture, String optionsId)
    {
        return fixture + "/" + optionsId + ".sql";
    }

    /** Fails when the dump differs from its file, or writes it there in the update mode. */
    void check(String fixture, String optionsId, String dump) throws IOException
    {
        Path file = directory.resolve(fileName(fixture, optionsId));
        if (update) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, dump, StandardCharsets.UTF_8);
            return;
        }
        assertThat(file).as("the golden file of " + fileName(fixture, optionsId) + "; run the test with -Dgolden.update=true to write it").exists();
        assertThat(dump).as(fileName(fixture, optionsId)).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Fails when a file is there that no case dumps, or deletes it in the update mode. */
    void checkNoOtherFiles(Set<String> fileNames) throws IOException
    {
        if (!Files.isDirectory(directory)) {
            assertThat(fileNames).as("cases without a golden directory " + directory).isEmpty();
            return;
        }
        List<Path> others;
        try (Stream<Path> files = Files.walk(directory)) {
            others = files.filter(Files::isRegularFile).filter(file -> !fileNames.contains(directory.relativize(file).toString().replace('\\', '/'))).toList();
        }
        if (update) {
            for (Path other : others) {
                Files.delete(other);
            }
            return;
        }
        assertThat(others).as("golden files that no case dumps; run the test with -Dgolden.update=true to delete them").isEmpty();
    }
}

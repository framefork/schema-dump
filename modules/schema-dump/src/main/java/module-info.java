/**
 * Loads the schema of a live MySQL or PostgreSQL database into a model through JDBC, and renders the model as a deterministic SQL file.
 *
 * <p>{@code org.framefork.schema.dump} holds the entry points, their options and the model. {@code org.framefork.schema.dump.format} holds what a reader of
 * the file needs: the annotations and the placeholders. Every other package is internal.
 */
module org.framefork.schema.dump {
    requires transitive java.sql;
    requires transitive org.jspecify;

    exports org.framefork.schema.dump;
    exports org.framefork.schema.dump.format;
}

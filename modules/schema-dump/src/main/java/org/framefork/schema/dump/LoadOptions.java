package org.framefork.schema.dump;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Which objects {@link SchemaLoader} reads. They never decide how the objects look in a file; {@link RenderOptions} do. Built with {@link #builder()};
 * every field has a default, and the builder rejects nulls. Immutable, with value semantics.
 */
public final class LoadOptions
{

    private final List<String> schemas;
    private final List<String> includes;
    private final List<String> excludes;
    private final boolean extensionObjects;
    private final List<Pattern> includePatterns;
    private final List<Pattern> excludePatterns;

    private LoadOptions(Builder builder)
    {
        this.schemas = List.copyOf(builder.schemas);
        this.includes = List.copyOf(builder.includes);
        this.excludes = List.copyOf(builder.excludes);
        this.extensionObjects = builder.extensionObjects;
        this.includePatterns = this.includes.stream().map(Pattern::compile).toList();
        this.excludePatterns = this.excludes.stream().map(Pattern::compile).toList();
    }

    /** Every object of the connection's default schemas, without what extensions own. */
    public static LoadOptions defaults()
    {
        return builder().build();
    }

    public static Builder builder()
    {
        return new Builder();
    }

    /** The schemas to load; empty means the connection's current database on MySQL and its current schema on PostgreSQL. */
    public List<String> schemas()
    {
        return schemas;
    }

    /** Regular expressions matched against the whole {@code schema.object}; empty means every object of the schemas. */
    public List<String> includes()
    {
        return includes;
    }

    /** Regular expressions matched against the whole {@code schema.object}, applied after the includes. */
    public List<String> excludes()
    {
        return excludes;
    }

    /** Whether the loader reads the objects that extensions own, by their dependency on the extension. Off by default. PostgreSQL only. */
    public boolean extensionObjects()
    {
        return extensionObjects;
    }

    /**
     * Whether the options select the object: it matches one of the {@link #includes()}, or there are none, and none of the {@link #excludes()}. Schemas are
     * not subject to the patterns: the loader reads the ones {@link #schemas()} names.
     *
     * @param object the object's bare name. A routine's name comes without argument types, so a pattern selects every overload of it or none.
     */
    public boolean selects(String schema, String object)
    {
        String qualifiedName = schema + "." + object;
        boolean included = includePatterns.isEmpty() || includePatterns.stream().anyMatch(pattern -> pattern.matcher(qualifiedName).matches());
        return included && excludePatterns.stream().noneMatch(pattern -> pattern.matcher(qualifiedName).matches());
    }

    @Override
    public boolean equals(@Nullable Object other)
    {
        return other instanceof LoadOptions that
            && schemas.equals(that.schemas)
            && includes.equals(that.includes)
            && excludes.equals(that.excludes)
            && extensionObjects == that.extensionObjects;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(schemas, includes, excludes, extensionObjects);
    }

    @Override
    public String toString()
    {
        return "LoadOptions[schemas=" + schemas + ", includes=" + includes + ", excludes=" + excludes + ", extensionObjects=" + extensionObjects + "]";
    }

    /** Builds {@link LoadOptions}. */
    public static final class Builder
    {

        private final List<String> schemas = new ArrayList<>();
        private final List<String> includes = new ArrayList<>();
        private final List<String> excludes = new ArrayList<>();
        private boolean extensionObjects;

        private Builder()
        {
        }

        /** Adds the schemas to the ones the builder already holds. */
        public Builder schemas(String... schemas)
        {
            return schemas(List.of(schemas));
        }

        /**
         * Adds the schemas to the ones the builder already holds.
         *
         * @throws NullPointerException when one of them is null
         */
        public Builder schemas(Collection<String> schemas)
        {
            schemas.forEach(value -> Objects.requireNonNull(value, "schema"));
            this.schemas.addAll(schemas);
            return this;
        }

        /** Adds the include patterns to the ones the builder already holds. */
        public Builder includes(String... patterns)
        {
            return includes(List.of(patterns));
        }

        /**
         * Adds the include patterns to the ones the builder already holds.
         *
         * @throws NullPointerException when one of them is null
         */
        public Builder includes(Collection<String> patterns)
        {
            patterns.forEach(value -> Objects.requireNonNull(value, "include"));
            this.includes.addAll(patterns);
            return this;
        }

        /** Adds the exclude patterns to the ones the builder already holds. */
        public Builder excludes(String... patterns)
        {
            return excludes(List.of(patterns));
        }

        /**
         * Adds the exclude patterns to the ones the builder already holds.
         *
         * @throws NullPointerException when one of them is null
         */
        public Builder excludes(Collection<String> patterns)
        {
            patterns.forEach(value -> Objects.requireNonNull(value, "exclude"));
            this.excludes.addAll(patterns);
            return this;
        }

        public Builder extensionObjects(boolean extensionObjects)
        {
            this.extensionObjects = extensionObjects;
            return this;
        }

        /** @throws java.util.regex.PatternSyntaxException when an include or exclude is no valid regular expression */
        public LoadOptions build()
        {
            return new LoadOptions(this);
        }
    }
}

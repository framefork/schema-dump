package org.framefork.schema.dump;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.framefork.schema.dump.internal.mysql.MySqlLoader;
import org.jspecify.annotations.Nullable;

/**
 * Which objects {@link SchemaLoader} reads. They never decide how the objects look in a file; {@link RenderOptions} do. Built with {@link #builder()};
 * every field has a default, and the builder rejects nulls. Immutable, with value semantics, in which the {@link #warnings()} listener counts by its own
 * {@code equals}, usually its identity.
 */
public final class LoadOptions
{

    private final List<String> schemas;
    private final List<String> includes;
    private final List<String> excludes;
    private final boolean extensionObjects;
    private final Set<ObjectKind> kinds;
    private final UnreadableDefinitionMode unreadableDefinitions;
    private final DependencyLoadMode dependencies;
    private final GeneratedInvisiblePrimaryKeyMode generatedInvisiblePrimaryKeys;
    private final Consumer<LoadWarning> warnings;
    private final List<Pattern> includePatterns;
    private final List<Pattern> excludePatterns;

    private LoadOptions(Builder builder)
    {
        this.schemas = List.copyOf(builder.schemas);
        this.includes = List.copyOf(builder.includes);
        this.excludes = List.copyOf(builder.excludes);
        this.extensionObjects = builder.extensionObjects;
        this.kinds = Collections.unmodifiableSet(EnumSet.copyOf(builder.kinds));
        this.unreadableDefinitions = builder.unreadableDefinitions;
        this.dependencies = builder.dependencies;
        this.generatedInvisiblePrimaryKeys = builder.generatedInvisiblePrimaryKeys;
        this.warnings = builder.warnings;
        this.includePatterns = this.includes.stream().map(Pattern::compile).toList();
        this.excludePatterns = this.excludes.stream().map(Pattern::compile).toList();
    }

    /**
     * Every object of the connection's default schemas, without what extensions own, and the objects they need; the load fails on a definition that the
     * user may not read, and shows MySQL's generated invisible primary keys when the connection's session shows them.
     */
    public static LoadOptions defaults()
    {
        return builder().build();
    }

    public static Builder builder()
    {
        return new Builder();
    }

    /**
     * The schemas to load; empty means the connection's current database on MySQL and its current schema on PostgreSQL. The load fails on a schema named
     * here that does not exist or that the user cannot see, as MySQL hides a schema from a user without any privilege in it.
     */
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
     * The kinds of objects to select; every kind by default. The loader skips the catalog queries of the kinds it leaves out, such as the selects of views
     * or the bodies of routines. A dependency is loaded whatever its kind, as {@link #dependencies()} says. An aggregate is a {@link ObjectKind#FUNCTION}.
     *
     * <p>A PostgreSQL sequence that a serial column names stays out of the file unless every table and view with such a column is in it too, see
     * {@link SchemaRenderer}. So without {@link ObjectKind#TABLE} or {@link ObjectKind#VIEW}, the file leaves out the sequences of the serial columns of
     * that kind, even with {@link ObjectKind#SEQUENCE}.
     *
     * <p>On MySQL, a schema holds the default collation that the renderer leaves out of the types of routines. With {@link ObjectKind#FUNCTION} or
     * {@link ObjectKind#PROCEDURE} but without {@link ObjectKind#SCHEMA}, the loader reads the schemas anyway, as dependencies, so the routines are
     * written as with every kind.
     */
    public Set<ObjectKind> kinds()
    {
        return kinds;
    }

    /** What the loader does with an object whose definition the user may not read. {@link UnreadableDefinitionMode#FAIL} by default. */
    public UnreadableDefinitionMode unreadableDefinitions()
    {
        return unreadableDefinitions;
    }

    /** Whether the loader reads the objects that the selected ones need. {@link DependencyLoadMode#LOAD} by default. */
    public DependencyLoadMode dependencies()
    {
        return dependencies;
    }

    /**
     * Whether the loader sees the primary keys that MySQL generates, {@code my_row_id}. {@link GeneratedInvisiblePrimaryKeyMode#SERVER} by default: the
     * model holds them when the connection's session shows them, as {@code show_gipk_in_create_table_and_information_schema} says. MySQL only.
     */
    public GeneratedInvisiblePrimaryKeyMode generatedInvisiblePrimaryKeys()
    {
        return generatedInvisiblePrimaryKeys;
    }

    /**
     * Where the loader sends each {@link LoadWarning}, as it meets it during the load; by default to the {@link System.Logger} named after the loader's
     * class, {@code org.framefork.schema.dump.internal.mysql.MySqlLoader}, at {@link System.Logger.Level#WARNING}. Only the MySQL loader warns. The listener
     * runs on the thread of the load; an exception it throws ends the load.
     */
    public Consumer<LoadWarning> warnings()
    {
        return warnings;
    }

    /**
     * Whether the options select the object: it matches one of the {@link #includes()}, or there are none, and none of the {@link #excludes()}. Schemas are
     * not subject to the patterns: the loader reads the ones {@link #schemas()} names.
     *
     * <p>This is the loader's own rule: of the objects of the {@link #kinds()} in the {@link #schemas()}, the loader selects exactly the ones this accepts.
     * A caller can use it to report which objects the patterns leave out.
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
            && extensionObjects == that.extensionObjects
            && kinds.equals(that.kinds)
            && unreadableDefinitions == that.unreadableDefinitions
            && dependencies == that.dependencies
            && generatedInvisiblePrimaryKeys == that.generatedInvisiblePrimaryKeys
            && warnings.equals(that.warnings);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(schemas, includes, excludes, extensionObjects, kinds, unreadableDefinitions, dependencies, generatedInvisiblePrimaryKeys, warnings);
    }

    @Override
    public String toString()
    {
        return "LoadOptions[schemas=" + schemas + ", includes=" + includes + ", excludes=" + excludes + ", extensionObjects=" + extensionObjects + ", kinds="
            + kinds + ", unreadableDefinitions=" + unreadableDefinitions + ", dependencies=" + dependencies + ", generatedInvisiblePrimaryKeys=" + generatedInvisiblePrimaryKeys + "]";
    }

    /**
     * Logs each warning's message at {@link System.Logger.Level#WARNING} to the {@link System.Logger} named
     * {@code org.framefork.schema.dump.internal.mysql.MySqlLoader}, as the MySQL loader did before it took a listener; only the MySQL loader warns. One
     * instance, so the default options stay equal.
     */
    private enum LogWarnings implements Consumer<LoadWarning>
    {
        INSTANCE;

        @Override
        public void accept(LoadWarning warning)
        {
            System.getLogger(MySqlLoader.class.getName()).log(System.Logger.Level.WARNING, warning.message());
        }
    }

    /** Builds {@link LoadOptions}. */
    public static final class Builder
    {

        private final List<String> schemas = new ArrayList<>();
        private final List<String> includes = new ArrayList<>();
        private final List<String> excludes = new ArrayList<>();
        private boolean extensionObjects;
        private EnumSet<ObjectKind> kinds = EnumSet.allOf(ObjectKind.class);
        private UnreadableDefinitionMode unreadableDefinitions = UnreadableDefinitionMode.FAIL;
        private DependencyLoadMode dependencies = DependencyLoadMode.LOAD;
        private GeneratedInvisiblePrimaryKeyMode generatedInvisiblePrimaryKeys = GeneratedInvisiblePrimaryKeyMode.SERVER;
        private Consumer<LoadWarning> warnings = LogWarnings.INSTANCE;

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

        /** Replaces the kinds to select, which are every kind by default. */
        public Builder kinds(ObjectKind... kinds)
        {
            return kinds(List.of(kinds));
        }

        /**
         * Replaces the kinds to select, which are every kind by default.
         *
         * @throws NullPointerException when one of them is null
         */
        public Builder kinds(Collection<ObjectKind> kinds)
        {
            kinds.forEach(value -> Objects.requireNonNull(value, "kind"));
            this.kinds = kinds.isEmpty() ? EnumSet.noneOf(ObjectKind.class) : EnumSet.copyOf(kinds);
            return this;
        }

        public Builder unreadableDefinitions(UnreadableDefinitionMode mode)
        {
            this.unreadableDefinitions = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder dependencies(DependencyLoadMode mode)
        {
            this.dependencies = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder generatedInvisiblePrimaryKeys(GeneratedInvisiblePrimaryKeyMode mode)
        {
            this.generatedInvisiblePrimaryKeys = Objects.requireNonNull(mode, "mode");
            return this;
        }

        /** Replaces the listener of the warnings, which logs them by default, see {@link LoadOptions#warnings()}. */
        public Builder warnings(Consumer<LoadWarning> listener)
        {
            this.warnings = Objects.requireNonNull(listener, "listener");
            return this;
        }

        /** @throws java.util.regex.PatternSyntaxException when an include or exclude is no valid regular expression */
        public LoadOptions build()
        {
            return new LoadOptions(this);
        }
    }
}

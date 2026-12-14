package org.framefork.schema.dump;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * How {@link SchemaRenderer} writes a {@link SchemaModel}: every choice about the file, none about which objects the database holds. Built with
 * {@link #builder()}; every field has a default, and the builder rejects nulls. Immutable, but without value semantics: it holds a predicate, which has no
 * equality.
 *
 * <p>The defaults give a file of the code as the database prints it, in an order that loads into an empty database: views and routines in full, no
 * annotations, the dependency objects, the {@code AUTO_INCREMENT} counters, the options of foreign servers and the versions of extensions left out, and
 * everything else kept.
 */
public final class RenderOptions
{

    /** The message that calling a MySQL procedure fails with when the file holds only its signature, unless the options name another. */
    public static final String DEFAULT_MYSQL_PROCEDURE_PLACEHOLDER_MESSAGE = "body not dumped";

    private final RenderOrder order;
    private final CodeMode views;
    private final CodeMode routines;
    private final boolean annotations;
    private final Predicate<View> columnAnnotations;
    private final String columnAnnotationsDescription;
    private final DependencyRenderMode dependencies;
    private final boolean stripAutoIncrement;
    private final boolean stripTableOptions;
    private final DefinerMode definer;
    private final String mysqlProcedurePlaceholderMessage;
    private final boolean fullAggregates;
    private final boolean viewOptions;
    private final boolean sequenceOptions;
    private final boolean typedTables;
    private final boolean notNullConstraints;
    private final boolean foreignServerOptions;
    private final boolean extensionVersions;
    private final boolean sessionPreamble;
    private final boolean separateConstraints;
    private final boolean inheritedColumns;
    private final boolean foreignTableOptions;
    private final boolean systemObjects;

    private RenderOptions(Builder builder)
    {
        this.order = builder.order;
        this.views = builder.views;
        this.routines = builder.routines;
        this.annotations = builder.annotations;
        this.columnAnnotations = builder.columnAnnotations;
        this.columnAnnotationsDescription = builder.columnAnnotationsDescription;
        this.dependencies = builder.dependencies;
        this.stripAutoIncrement = builder.stripAutoIncrement;
        this.stripTableOptions = builder.stripTableOptions;
        this.definer = builder.definer;
        this.mysqlProcedurePlaceholderMessage = builder.mysqlProcedurePlaceholderMessage;
        this.fullAggregates = builder.fullAggregates;
        this.viewOptions = builder.viewOptions;
        this.sequenceOptions = builder.sequenceOptions;
        this.typedTables = builder.typedTables;
        this.notNullConstraints = builder.notNullConstraints;
        this.foreignServerOptions = builder.foreignServerOptions;
        this.extensionVersions = builder.extensionVersions;
        this.sessionPreamble = builder.sessionPreamble;
        this.separateConstraints = builder.separateConstraints;
        this.inheritedColumns = builder.inheritedColumns;
        this.foreignTableOptions = builder.foreignTableOptions;
        this.systemObjects = builder.systemObjects;
    }

    /**
     * The {@link RenderOrder#LOAD} order, views and routines with their code, no annotations, the dependency objects, the {@code AUTO_INCREMENT} counters
     * left out, and the table options and definers as the database prints them.
     */
    public static RenderOptions defaults()
    {
        return builder().build();
    }

    public static Builder builder()
    {
        return new Builder();
    }

    /** The order of the objects in the file. {@link RenderOrder#LOAD} by default. */
    public RenderOrder order()
    {
        return order;
    }

    /** How much of the views and materialized views the file holds. {@link CodeMode#FULL} by default. */
    public CodeMode views()
    {
        return views;
    }

    /** How much of the functions, procedures and aggregates the file holds. {@link CodeMode#FULL} by default. */
    public CodeMode routines()
    {
        return routines;
    }

    /**
     * Whether the file holds the {@link org.framefork.schema.dump.format.Annotations} lines that state what SQL cannot, such as {@code @overload} or
     * {@code @not-generated}, apart from the column annotations, which {@link #columnAnnotations()} decides. Off by default. MySQL files hold no
     * annotations besides the column annotations.
     */
    public boolean annotations()
    {
        return annotations;
    }

    /**
     * Which views get a {@link org.framefork.schema.dump.format.ColumnAnnotation} line per column above their statement, with the column's type, and a
     * {@code @no-columns} line when they have no columns. None by default.
     *
     * <p>On MySQL, the view mode {@link CodeMode#SIGNATURES} needs them above every view, as its placeholder select states no types: the renderer fails on a
     * view that the predicate does not accept. It checks each view, so with no views in the model it does not fail.
     */
    public Predicate<View> columnAnnotations()
    {
        return columnAnnotations;
    }

    /**
     * What the file does with the dependency objects, see {@link DependencyRenderMode}. {@link DependencyRenderMode#RENDER} by default. A MySQL model holds no
     * dependencies between objects, so on MySQL every mode gives the same file.
     */
    public DependencyRenderMode dependencies()
    {
        return dependencies;
    }

    /** Whether the {@code AUTO_INCREMENT=} option, which counts the rows ever inserted, is left out of every MySQL {@code CREATE TABLE}. On by default. */
    public boolean stripAutoIncrement()
    {
        return stripAutoIncrement;
    }

    /**
     * Whether the {@code ENGINE=}, {@code DEFAULT CHARSET=}, {@code COLLATE=} and {@code ROW_FORMAT=} options are left out of every MySQL
     * {@code CREATE TABLE}, for servers that differ in those defaults. A {@code DEFAULT CHARSET=} that decides the length of text columns, such as
     * {@code utf16}, stays. Off by default.
     */
    public boolean stripTableOptions()
    {
        return stripTableOptions;
    }

    /**
     * What a MySQL view's {@code CREATE VIEW} says of the account its select runs as. {@link DefinerMode#KEEP} by default. The statements of routines never
     * name their definer: the renderer builds them from the catalog without it.
     */
    public DefinerMode definer()
    {
        return definer;
    }

    /**
     * The message that calling a MySQL procedure fails with when the file holds only its signature, see
     * {@link org.framefork.schema.dump.format.MySqlRoutinePlaceholder#procedure(String)}. {@value #DEFAULT_MYSQL_PROCEDURE_PLACEHOLDER_MESSAGE} by default.
     */
    public String mysqlProcedurePlaceholderMessage()
    {
        return mysqlProcedurePlaceholderMessage;
    }

    /**
     * Whether a PostgreSQL aggregate states every option of {@code CREATE AGGREGATE}, such as {@code FINALFUNC_EXTRA}, {@code HYPOTHETICAL} or a
     * moving-aggregate mode, which it needs to load as it was. Off, it states only the state function and type, the final function and the initial state.
     * On by default.
     */
    public boolean fullAggregates()
    {
        return fullAggregates;
    }

    /**
     * Whether a PostgreSQL view states its options, such as {@code security_barrier} or a materialized view's storage parameters, and, with the
     * view mode {@link CodeMode#FULL}, its {@code WITH CHECK OPTION}. On by default. It does not change a MySQL file.
     */
    public boolean viewOptions()
    {
        return viewOptions;
    }

    /**
     * Whether a PostgreSQL sequence states its {@code CACHE} when it is not 1, and an identity column states the name and options of its sequence.
     * On by default.
     */
    public boolean sequenceOptions()
    {
        return sequenceOptions;
    }

    /**
     * Whether a PostgreSQL typed table states the composite type it was created {@code OF}, instead of only its columns. On by default.
     */
    public boolean typedTables()
    {
        return typedTables;
    }

    /**
     * Whether a PostgreSQL 18 column states its {@code NOT NULL} constraint's name, when it is not the one the database would choose, and its
     * {@code NO INHERIT}. On by default.
     */
    public boolean notNullConstraints()
    {
        return notNullConstraints;
    }

    /**
     * Whether a PostgreSQL foreign server states its options, such as the host and the database it connects to, which differ from one
     * environment to the next. Off by default: the server is created without them.
     */
    public boolean foreignServerOptions()
    {
        return foreignServerOptions;
    }

    /**
     * Whether a PostgreSQL extension states its installed version. Off by default: the target creates the version its server offers.
     */
    public boolean extensionVersions()
    {
        return extensionVersions;
    }

    /**
     * Whether a PostgreSQL file starts with the session settings it loads with: {@code check_function_bodies} off, so a function body may use what
     * comes later in the file, {@code client_min_messages} at {@code warning}, and the {@code search_path} of the session that loaded the model, which its
     * expressions assume. On by default.
     */
    public boolean sessionPreamble()
    {
        return sessionPreamble;
    }

    /**
     * Whether a PostgreSQL file adds some constraints and indexes after their own tables, as {@code ALTER TABLE}, {@code ALTER DOMAIN} or
     * {@code CREATE INDEX} statements: the foreign keys, so that tables that reference each other load, the constraints added {@code NOT VALID} or
     * {@code NOT ENFORCED}, which a {@code CREATE} statement would validate, the unique constraints that duplicate an earlier one, which a
     * {@code CREATE TABLE} would drop, and the indexes and checks that need their own table, such as through a function that takes its rows. Each comes
     * after the objects it needs, not after every table of the file. What a partition gets from such a constraint or index of its partitioned table is left
     * out, as that one's statement gives it to the partitions. Off, they stand in their table's or domain's statement, and a file in the order
     * {@link RenderOrder#LOAD} may not load: a foreign key does not order its table after the one it references, so a foreign key to a table that comes
     * later in the file, such as one of another schema or of a cycle, fails. On by default.
     */
    public boolean separateConstraints()
    {
        return separateConstraints;
    }

    /**
     * Whether a PostgreSQL table that inherits from others states the columns and constraints it inherits too. Off by default: it states only its own,
     * {@code INHERITS} gives it the others, and an {@code ALTER COLUMN} after it sets what it changes on an inherited column, such as a {@code NOT NULL} or a
     * default that its parents do not have. A partition states every column either way; off, it leaves out the identity of a column, which attaching it
     * to its partitioned table gives it.
     */
    public boolean inheritedColumns()
    {
        return inheritedColumns;
    }

    /**
     * Whether a PostgreSQL foreign table states its options, such as the {@code table_name} it reads. On by default. The options of its columns, such
     * as {@code column_name}, are not loaded, so no file states them.
     */
    public boolean foreignTableOptions()
    {
        return foreignTableOptions;
    }

    /**
     * Whether the file holds the dependency objects of {@code pg_catalog} and {@code information_schema}, such as the domain
     * {@code information_schema.cardinal_number}, which every PostgreSQL database has. Off by default.
     */
    public boolean systemObjects()
    {
        return systemObjects;
    }

    @Override
    public String toString()
    {
        return "RenderOptions[order=" + order + ", views=" + views + ", routines=" + routines + ", annotations=" + annotations + ", columnAnnotations=" + columnAnnotationsDescription
            + ", dependencies=" + dependencies + ", stripAutoIncrement=" + stripAutoIncrement + ", stripTableOptions=" + stripTableOptions + ", definer=" + definer
            + ", mysqlProcedurePlaceholderMessage=" + mysqlProcedurePlaceholderMessage + ", fullAggregates=" + fullAggregates + ", viewOptions=" + viewOptions
            + ", sequenceOptions=" + sequenceOptions + ", typedTables=" + typedTables + ", notNullConstraints=" + notNullConstraints + ", foreignServerOptions="
            + foreignServerOptions + ", extensionVersions=" + extensionVersions + ", sessionPreamble=" + sessionPreamble + ", separateConstraints=" + separateConstraints
            + ", inheritedColumns=" + inheritedColumns + ", foreignTableOptions=" + foreignTableOptions + ", systemObjects=" + systemObjects + "]";
    }

    /** Builds {@link RenderOptions}. */
    public static final class Builder
    {

        private RenderOrder order = RenderOrder.LOAD;
        private CodeMode views = CodeMode.FULL;
        private CodeMode routines = CodeMode.FULL;
        private boolean annotations;
        private Predicate<View> columnAnnotations = view -> false;
        private String columnAnnotationsDescription = "none";
        private DependencyRenderMode dependencies = DependencyRenderMode.RENDER;
        private boolean stripAutoIncrement = true;
        private boolean stripTableOptions;
        private DefinerMode definer = DefinerMode.KEEP;
        private String mysqlProcedurePlaceholderMessage = DEFAULT_MYSQL_PROCEDURE_PLACEHOLDER_MESSAGE;
        private boolean fullAggregates = true;
        private boolean viewOptions = true;
        private boolean sequenceOptions = true;
        private boolean typedTables = true;
        private boolean notNullConstraints = true;
        private boolean foreignServerOptions;
        private boolean extensionVersions;
        private boolean sessionPreamble = true;
        private boolean separateConstraints = true;
        private boolean inheritedColumns;
        private boolean foreignTableOptions = true;
        private boolean systemObjects;

        private Builder()
        {
        }

        public Builder order(RenderOrder order)
        {
            this.order = Objects.requireNonNull(order, "order");
            return this;
        }

        public Builder views(CodeMode mode)
        {
            this.views = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder routines(CodeMode mode)
        {
            this.routines = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder annotations(boolean annotations)
        {
            this.annotations = annotations;
            return this;
        }

        /** Column annotations above every view, or above none. */
        public Builder columnAnnotations(boolean everyView)
        {
            this.columnAnnotations = everyView ? view -> true : view -> false;
            this.columnAnnotationsDescription = everyView ? "all" : "none";
            return this;
        }

        /** Column annotations above the views that the predicate accepts. */
        public Builder columnAnnotations(Predicate<View> views)
        {
            this.columnAnnotations = Objects.requireNonNull(views, "views");
            this.columnAnnotationsDescription = "some";
            return this;
        }

        public Builder dependencies(DependencyRenderMode mode)
        {
            this.dependencies = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder stripAutoIncrement(boolean stripAutoIncrement)
        {
            this.stripAutoIncrement = stripAutoIncrement;
            return this;
        }

        public Builder stripTableOptions(boolean stripTableOptions)
        {
            this.stripTableOptions = stripTableOptions;
            return this;
        }

        public Builder definer(DefinerMode mode)
        {
            this.definer = Objects.requireNonNull(mode, "mode");
            return this;
        }

        public Builder mysqlProcedurePlaceholderMessage(String message)
        {
            this.mysqlProcedurePlaceholderMessage = Objects.requireNonNull(message, "message");
            return this;
        }

        public Builder fullAggregates(boolean fullAggregates)
        {
            this.fullAggregates = fullAggregates;
            return this;
        }

        public Builder viewOptions(boolean viewOptions)
        {
            this.viewOptions = viewOptions;
            return this;
        }

        public Builder sequenceOptions(boolean sequenceOptions)
        {
            this.sequenceOptions = sequenceOptions;
            return this;
        }

        public Builder typedTables(boolean typedTables)
        {
            this.typedTables = typedTables;
            return this;
        }

        public Builder notNullConstraints(boolean notNullConstraints)
        {
            this.notNullConstraints = notNullConstraints;
            return this;
        }

        public Builder foreignServerOptions(boolean foreignServerOptions)
        {
            this.foreignServerOptions = foreignServerOptions;
            return this;
        }

        public Builder extensionVersions(boolean extensionVersions)
        {
            this.extensionVersions = extensionVersions;
            return this;
        }

        public Builder sessionPreamble(boolean sessionPreamble)
        {
            this.sessionPreamble = sessionPreamble;
            return this;
        }

        public Builder separateConstraints(boolean separateConstraints)
        {
            this.separateConstraints = separateConstraints;
            return this;
        }

        public Builder inheritedColumns(boolean inheritedColumns)
        {
            this.inheritedColumns = inheritedColumns;
            return this;
        }

        public Builder foreignTableOptions(boolean foreignTableOptions)
        {
            this.foreignTableOptions = foreignTableOptions;
            return this;
        }

        public Builder systemObjects(boolean systemObjects)
        {
            this.systemObjects = systemObjects;
            return this;
        }

        public RenderOptions build()
        {
            return new RenderOptions(this);
        }
    }
}

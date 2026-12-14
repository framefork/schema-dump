package org.framefork.schema.dump;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * How {@link SchemaRenderer} writes a {@link SchemaModel}: every choice about the file, none about which objects the database holds. Built with
 * {@link #builder()}; every field has a default, and the builder rejects nulls. Immutable, but without value semantics: it holds a predicate, which has no
 * equality.
 *
 * <p>The defaults give a file of the code as the database prints it, in an order that loads into an empty database: views and routines in full, no
 * annotations, the dependency objects, the {@code AUTO_INCREMENT} counters, the options of foreign servers, the versions of extensions, and the owners,
 * privileges, row-level security and sequence values left out, and everything else kept.
 */
public final class RenderOptions
{

    /** The message that calling a MySQL procedure fails with when the file holds only its signature, unless the options name another. */
    public static final String DEFAULT_MYSQL_PROCEDURE_PLACEHOLDER_MESSAGE = "body not dumped";

    /** The MySQL table options that {@link Builder#stripTableOptions(boolean) stripTableOptions(true)} leaves out, which servers differ in by default. */
    public static final Set<String> SERVER_TABLE_OPTIONS = Set.of("ENGINE", "DEFAULT CHARSET", "COLLATE", "ROW_FORMAT");

    private final RenderOrder order;
    private final CodeMode views;
    private final CodeMode routines;
    private final boolean annotations;
    private final Predicate<View> columnAnnotations;
    private final String columnAnnotationsDescription;
    private final DependencyRenderMode dependencies;
    private final boolean stripAutoIncrement;
    private final Set<String> stripTableOptions;
    private final DefinerMode definer;
    private final @Nullable String definerAccount;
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
    private final boolean owners;
    private final boolean grants;
    private final boolean rowLevelSecurity;
    private final boolean sequenceValues;
    private final boolean storedSqlModes;
    private final boolean databaseStatements;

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
        this.definerAccount = builder.definerAccount;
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
        this.owners = builder.owners;
        this.grants = builder.grants;
        this.rowLevelSecurity = builder.rowLevelSecurity;
        this.sequenceValues = builder.sequenceValues;
        this.storedSqlModes = builder.storedSqlModes;
        this.databaseStatements = builder.databaseStatements;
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
     * What the file does with the dependency objects, see {@link DependencyRenderMode}. {@link DependencyRenderMode#RENDER} by default. On MySQL, only the
     * views of the view mode {@link CodeMode#FULL} have them.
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
     * The options that are left out of every MySQL {@code CREATE TABLE}, by their names as {@code SHOW CREATE TABLE} writes them in upper case, such as
     * {@code ENGINE}, {@code DEFAULT CHARSET} or {@code STATS_SAMPLE_PAGES}. A {@code DEFAULT CHARSET=} that decides the length of text columns, such as
     * {@code utf16}, stays. A name that no table has changes nothing, and the options that the server prints inside a version comment, such as
     * {@code ENCRYPTION} and {@code TABLESPACE}, are never left out. None by default; {@link #SERVER_TABLE_OPTIONS} with
     * {@link Builder#stripTableOptions(boolean) stripTableOptions(true)}.
     */
    public Set<String> stripTableOptions()
    {
        return stripTableOptions;
    }

    /**
     * What the statement of a MySQL view, routine, trigger or event says of the account it runs as, its {@code DEFINER=}. {@link DefinerMode#KEEP} by
     * default.
     */
    public DefinerMode definer()
    {
        return definer;
    }

    /** The account of {@link DefinerMode#REWRITE}, as {@code user@host}, or null with any other mode. */
    public @Nullable String definerAccount()
    {
        return definerAccount;
    }

    /**
     * Whether a MySQL routine, trigger or event is created in the SQL mode it was created with, and an event also in its time zone: the file sets them
     * around its statement and sets the session's own back after it. Without them, it loads in the session's, which may read its body otherwise, such as a
     * backslash in a string, and an event's schedule in another time zone. On by default.
     */
    public boolean storedSqlModes()
    {
        return storedSqlModes;
    }

    /**
     * Whether a MySQL file creates the schemas of its objects, with {@code CREATE DATABASE IF NOT EXISTS} and their default character set and collation,
     * then sets them on a database that exists with {@code ALTER DATABASE}; and puts a {@code USE} of its schema before each view, routine, trigger and
     * event, as a view's select and a routine's body name the functions and tables of their own schema without it. On by default.
     */
    public boolean databaseStatements()
    {
        return databaseStatements;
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
     * view mode {@link CodeMode#FULL}, a PostgreSQL or MySQL view its {@code WITH CHECK OPTION}. On by default.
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
     * Whether a file starts with the session settings it loads with. On PostgreSQL: {@code check_function_bodies} off, so a function body may use what
     * comes later in the file, {@code client_min_messages} at {@code warning}, and the {@code search_path} of the session that loaded the model, which its
     * expressions assume. On MySQL: {@code SET NAMES utf8mb4}, the foreign key checks off, so a table may reference one that comes later, and the SQL mode
     * {@code NO_AUTO_VALUE_ON_ZERO} alone, which accepts the zero dates of a lax one; each view is created in the session's own SQL mode, in which MySQL
     * derives whether a column of a view may be null, and the file ends with the foreign key checks on and the session's own SQL mode. On by default.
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

    /**
     * Whether a PostgreSQL file sets the owner of each object, with {@code ALTER … OWNER TO}. The file creates no roles: the roles have to exist in the
     * database it loads into. Off by default.
     */
    public boolean owners()
    {
        return owners;
    }

    /**
     * Whether a PostgreSQL file states how the privileges on each object differ from the ones it has without any, with {@code GRANT} and {@code REVOKE}
     * statements at its end. A privilege that a role granted through a grant option is granted as that role, with {@code SET ROLE}. The file creates no
     * roles: the roles have to exist in the database it loads into. Without {@link #owners()}, the role that loads the file owns the objects, so a
     * privilege revoked from the owner stays revoked only from the source's owner, and a privilege that the owner granted is granted by the role that
     * loads the file. Off by default.
     */
    public boolean grants()
    {
        return grants;
    }

    /**
     * Whether a PostgreSQL file enables row-level security on the tables that have it, with {@code ENABLE} and {@code FORCE ROW LEVEL SECURITY},
     * and creates their policies at its end. A policy that names roles needs them in the database the file loads into. Off by default.
     */
    public boolean rowLevelSecurity()
    {
        return rowLevelSecurity;
    }

    /**
     * Whether a PostgreSQL file sets the value of each sequence and identity column that was used, with {@code SELECT setval(…)}, so the next
     * value follows the last one the source gave. Off by default: two files of a database in use stay the same.
     */
    public boolean sequenceValues()
    {
        return sequenceValues;
    }

    @Override
    public String toString()
    {
        return "RenderOptions[order=" + order + ", views=" + views + ", routines=" + routines + ", annotations=" + annotations + ", columnAnnotations=" + columnAnnotationsDescription
            + ", dependencies=" + dependencies + ", stripAutoIncrement=" + stripAutoIncrement + ", stripTableOptions=" + new TreeSet<>(stripTableOptions) + ", definer=" + definer
            + (definerAccount == null ? "" : " " + definerAccount)
            + ", mysqlProcedurePlaceholderMessage=" + mysqlProcedurePlaceholderMessage + ", fullAggregates=" + fullAggregates + ", viewOptions=" + viewOptions
            + ", sequenceOptions=" + sequenceOptions + ", typedTables=" + typedTables + ", notNullConstraints=" + notNullConstraints + ", foreignServerOptions="
            + foreignServerOptions + ", extensionVersions=" + extensionVersions + ", sessionPreamble=" + sessionPreamble + ", separateConstraints=" + separateConstraints
            + ", inheritedColumns=" + inheritedColumns + ", foreignTableOptions=" + foreignTableOptions + ", systemObjects=" + systemObjects + ", owners=" + owners
            + ", grants=" + grants + ", rowLevelSecurity=" + rowLevelSecurity + ", sequenceValues=" + sequenceValues
            + ", storedSqlModes=" + storedSqlModes + ", databaseStatements=" + databaseStatements + "]";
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
        private Set<String> stripTableOptions = Set.of();
        private DefinerMode definer = DefinerMode.KEEP;
        private @Nullable String definerAccount;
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
        private boolean owners;
        private boolean grants;
        private boolean rowLevelSecurity;
        private boolean sequenceValues;
        private boolean storedSqlModes = true;
        private boolean databaseStatements = true;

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

        /** {@link RenderOptions#SERVER_TABLE_OPTIONS} with {@code true}, none with {@code false}. */
        public Builder stripTableOptions(boolean stripTableOptions)
        {
            this.stripTableOptions = stripTableOptions ? SERVER_TABLE_OPTIONS : Set.of();
            return this;
        }

        /** The table options to leave out, by name, see {@link RenderOptions#stripTableOptions()}; the case of a name does not count. */
        public Builder stripTableOptions(Set<String> names)
        {
            this.stripTableOptions = names.stream().map(name -> Objects.requireNonNull(name, "name").toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
            return this;
        }

        /** @throws IllegalArgumentException for {@link DefinerMode#REWRITE}, which needs the account, see {@link #definer(DefinerMode, String)} */
        public Builder definer(DefinerMode mode)
        {
            if (Objects.requireNonNull(mode, "mode") == DefinerMode.REWRITE) {
                throw new IllegalArgumentException("The definer mode REWRITE needs the account to write, as definer(DefinerMode.REWRITE, \"user@host\")");
            }
            this.definer = mode;
            this.definerAccount = null;
            return this;
        }

        /**
         * The definer mode {@link DefinerMode#REWRITE} with its account.
         *
         * @param account the account, as {@code user@host}, such as {@code app@%}; the host is what follows the last {@code @}
         * @throws IllegalArgumentException for another mode, or for an account without a {@code @}
         */
        public Builder definer(DefinerMode mode, String account)
        {
            Objects.requireNonNull(account, "account");
            if (Objects.requireNonNull(mode, "mode") != DefinerMode.REWRITE) {
                throw new IllegalArgumentException("Only the definer mode REWRITE takes an account, not " + mode);
            }
            if (account.lastIndexOf('@') <= 0) {
                throw new IllegalArgumentException("The definer account is user@host, not " + account);
            }
            this.definer = mode;
            this.definerAccount = account;
            return this;
        }

        public Builder storedSqlModes(boolean storedSqlModes)
        {
            this.storedSqlModes = storedSqlModes;
            return this;
        }

        public Builder databaseStatements(boolean databaseStatements)
        {
            this.databaseStatements = databaseStatements;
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

        public Builder owners(boolean owners)
        {
            this.owners = owners;
            return this;
        }

        public Builder grants(boolean grants)
        {
            this.grants = grants;
            return this;
        }

        public Builder rowLevelSecurity(boolean rowLevelSecurity)
        {
            this.rowLevelSecurity = rowLevelSecurity;
            return this;
        }

        public Builder sequenceValues(boolean sequenceValues)
        {
            this.sequenceValues = sequenceValues;
            return this;
        }

        public RenderOptions build()
        {
            return new RenderOptions(this);
        }
    }
}

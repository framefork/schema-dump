package org.framefork.schema.dump;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * How {@link SchemaRenderer} writes a {@link SchemaModel}: every choice about the file, none about which objects the database holds. Built with
 * {@link #builder()}; every field has a default, and the builder rejects nulls. Immutable, but without value semantics: it holds a predicate, which has no
 * equality.
 */
public final class RenderOptions
{

    private final CodeMode views;
    private final CodeMode routines;
    private final Predicate<View> columnAnnotations;
    private final String columnAnnotationsDescription;

    private RenderOptions(Builder builder)
    {
        this.views = builder.views;
        this.routines = builder.routines;
        this.columnAnnotations = builder.columnAnnotations;
        this.columnAnnotationsDescription = builder.columnAnnotationsDescription;
    }

    /** Views and routines with their code, and no column annotations. */
    public static RenderOptions defaults()
    {
        return builder().build();
    }

    public static Builder builder()
    {
        return new Builder();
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
     * Which views get a {@link org.framefork.schema.dump.format.ColumnAnnotation} line per column above their statement, with the column's type. None by
     * default.
     */
    public Predicate<View> columnAnnotations()
    {
        return columnAnnotations;
    }

    @Override
    public String toString()
    {
        return "RenderOptions[views=" + views + ", routines=" + routines + ", columnAnnotations=" + columnAnnotationsDescription + "]";
    }

    /** Builds {@link RenderOptions}. */
    public static final class Builder
    {

        private CodeMode views = CodeMode.FULL;
        private CodeMode routines = CodeMode.FULL;
        private Predicate<View> columnAnnotations = view -> false;
        private String columnAnnotationsDescription = "none";

        private Builder()
        {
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

        public RenderOptions build()
        {
            return new RenderOptions(this);
        }
    }
}

SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app.indexed (
  a integer,
  b text,
  c integer,
  "Mixed C" integer,
  "order" integer,
  lower text,
  d timestamp without time zone,
  tags text[]
);
CREATE INDEX "Quoted Index" ON app.indexed USING btree (a, b);
CREATE INDEX block_range ON app.indexed USING brin (a);
CREATE INDEX collated ON app.indexed USING btree (b COLLATE "C" DESC NULLS LAST, c);
CREATE INDEX expression ON app.indexed USING btree (((a + 1)), b);
CREATE INDEX expression_case ON app.indexed USING btree ((
CASE
    WHEN (a > 0) THEN b
    ELSE NULL::text
END) COLLATE "C");
CREATE INDEX expression_cast ON app.indexed USING btree (((a)::text));
CREATE INDEX expression_coalesce ON app.indexed USING btree (COALESCE(a, c));
CREATE INDEX expression_named_like_column ON app.indexed USING btree (lower(b) text_pattern_ops DESC, a);
CREATE INDEX expression_truncated ON app.indexed USING btree (date_trunc('day'::text, d) DESC, a);
CREATE INDEX expression_upper ON app.indexed USING btree (upper(b));
CREATE INDEX gin ON app.indexed USING gin (tags);
CREATE INDEX hashed ON app.indexed USING hash (a);
CREATE INDEX included ON app.indexed USING btree (a) INCLUDE (b);
CREATE INDEX mixed_names ON app.indexed USING btree ("Mixed C", "order");
CREATE INDEX operator_class ON app.indexed USING btree (b text_pattern_ops, a);
CREATE INDEX operator_class_parameters ON app.indexed USING gist (to_tsvector('simple'::regconfig, b) tsvector_ops (siglen='100'));
CREATE INDEX ordered ON app.indexed USING btree (a DESC NULLS LAST, c NULLS FIRST, b DESC);
CREATE INDEX partial ON app.indexed USING btree (a) WHERE (c > 0);
CREATE UNIQUE INDEX unique_expression ON app.indexed USING btree (((a + c)));
CREATE UNIQUE INDEX unique_null ON app.indexed USING btree (c) NULLS NOT DISTINCT;
CREATE UNIQUE INDEX unique_pair ON app.indexed USING btree (a, c);

CREATE TABLE app.one (
  id integer NOT NULL,
  x integer,
  y integer,
  z integer,
  r int4range,
  CONSTRAINT one_pkey PRIMARY KEY (id),
  CONSTRAINT same_unique UNIQUE (y),
  CONSTRAINT same_exclude EXCLUDE USING gist (r WITH &&),
  CONSTRAINT same_name CHECK ((x > 0))
);

CREATE TABLE app.two (
  id integer
);
CREATE INDEX other_name ON app.two USING btree (id);
CREATE INDEX same_foreign ON app.two USING btree (id);
CREATE INDEX same_name ON app.two USING btree (id);

CREATE TABLE app_reporting.two (
  id integer
);
CREATE INDEX same_exclude ON app_reporting.two USING btree (id DESC);
CREATE INDEX same_name ON app_reporting.two USING btree (id);
CREATE INDEX same_unique ON app_reporting.two USING btree (id);

ALTER TABLE app.one ADD CONSTRAINT same_foreign FOREIGN KEY (z) REFERENCES app.one(id);

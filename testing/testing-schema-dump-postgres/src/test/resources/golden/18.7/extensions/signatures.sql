CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app.pair AS (
  a app.tiny_state,
  b app.tiny_amount,
  c app.tiny_pair,
  d app.hstore
);

-- @not-generated
CREATE TYPE app.tiny_pair AS (
  a app.tiny_state,
  b app.tiny_amount
);

CREATE TYPE app_reporting.tiny_state AS ENUM ('x');

CREATE DOMAIN app.own AS app.tiny_amount
  CONSTRAINT own_check CHECK (((VALUE)::numeric < (9)::numeric));

-- @not-generated
CREATE DOMAIN app.tiny_amount AS numeric(7,2) NOT NULL
  CONSTRAINT tiny_amount_check CHECK ((VALUE > (0)::numeric));

-- @not-generated
CREATE DOMAIN app.tiny_list AS integer[];

-- @not-generated
CREATE DOMAIN app.tiny_over AS app.tiny_amount;

CREATE TABLE app.child (
  id integer NOT NULL DEFAULT nextval('app.tiny_table_id_seq'::regclass),
  code text NOT NULL,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  amount app.tiny_amount,
  more integer
) INHERITS (app.tiny_table);

CREATE TABLE app.svals (
  entry integer NOT NULL,
  CONSTRAINT svals_pkey PRIMARY KEY (entry)
);

CREATE TABLE app.tiny_as_table (
  entry integer NOT NULL,
  CONSTRAINT tiny_as_table_pkey PRIMARY KEY (entry)
);

-- @not-generated
CREATE TABLE app.tiny_rowtype (
  id integer,
  amount app.tiny_amount,
  matrix integer[][]
);

CREATE TABLE app.uses (
  id integer NOT NULL,
  owner integer,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  states app.tiny_state[],
  amount app.tiny_amount,
  over app.tiny_over,
  list app.tiny_list,
  amounts app.tiny_amount[],
  pair app.tiny_pair,
  pairs app.tiny_pair[],
  span app.tiny_span,
  attrs app.hstore,
  email elsewhere.citext NOT NULL,
  emails elsewhere.citext[],
  entry app.tiny_table,
  n integer DEFAULT nextval('app.tiny_seq'::regclass),
  name text,
  CONSTRAINT uses_pkey PRIMARY KEY (id),
  CONSTRAINT uses_email_key UNIQUE (email),
  CONSTRAINT uses_owner_fkey FOREIGN KEY (owner) REFERENCES app.tiny_table(id)
);
CREATE INDEX uses_name ON app.uses USING gin (name app.gin_trgm_ops);

CREATE TABLE app_reporting.tiny_table (
  id integer NOT NULL,
  CONSTRAINT tiny_table_pkey PRIMARY KEY (id)
);

-- @overload 2
CREATE FUNCTION app.each(z integer) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.row_pairs() RETURNS SETOF app.tiny_pair LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.row_states() RETURNS SETOF app.tiny_state LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.row_types() RETURNS SETOF app.tiny_rowtype LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.row_views() RETURNS SETOF app.tiny_view LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE FUNCTION app.similarity(a integer, b integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.takes(a app.tiny_state, b app.tiny_amount, c app.tiny_pair, d app.tiny_table, e app.hstore, f app.tiny_view) RETURNS app.tiny_amount LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE FUNCTION app.tiny_call(a text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
-- @table
CREATE FUNCTION app.tiny_rows(z date) RETURNS SETOF date LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 3
CREATE FUNCTION app.tiny_rows(zz text) RETURNS SETOF text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.tiny_touch(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @column id integer
-- @column owner integer
-- @column state app.tiny_state
-- @column states app.tiny_state[]
-- @column amount app.tiny_amount
-- @column over app.tiny_over
-- @column list app.tiny_list
-- @column amounts app.tiny_amount[]
-- @column pair app.tiny_pair
-- @column pairs app.tiny_pair[]
-- @column span app.tiny_span
-- @column attrs app.hstore
-- @column email elsewhere.citext
-- @column emails elsewhere.citext[]
-- @column entry app.tiny_table
-- @column n integer
-- @column name text
-- @column s real
CREATE VIEW app.of_uses AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::integer AS owner,
  NULL::app.tiny_state AS state,
  NULL::app.tiny_state[] AS states,
  NULL::app.tiny_amount AS amount,
  NULL::app.tiny_over AS over,
  NULL::app.tiny_list AS list,
  NULL::app.tiny_amount[] AS amounts,
  NULL::app.tiny_pair AS pair,
  NULL::app.tiny_pair[] AS pairs,
  NULL::app.tiny_span AS span,
  NULL::app.hstore AS attrs,
  NULL::elsewhere.citext AS email,
  NULL::elsewhere.citext[] AS emails,
  NULL::app.tiny_table AS entry,
  NULL::integer AS n,
  NULL::text AS name,
  NULL::real AS s
WHERE false;

-- @column id integer
-- @column amount app.tiny_amount
-- @not-generated
CREATE VIEW app.tiny_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::app.tiny_amount AS amount
WHERE false;

-- @column id integer
-- @column owner integer
-- @column state app.tiny_state
-- @column states app.tiny_state[]
-- @column amount app.tiny_amount
-- @column over app.tiny_over
-- @column list app.tiny_list
-- @column amounts app.tiny_amount[]
-- @column pair app.tiny_pair
-- @column pairs app.tiny_pair[]
-- @column span app.tiny_span
-- @column attrs app.hstore
-- @column email elsewhere.citext
-- @column emails elsewhere.citext[]
-- @column entry app.tiny_table
-- @column n integer
-- @column name text
CREATE MATERIALIZED VIEW app.stored_uses AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::integer AS owner,
  NULL::app.tiny_state AS state,
  NULL::app.tiny_state[] AS states,
  NULL::app.tiny_amount AS amount,
  NULL::app.tiny_over AS over,
  NULL::app.tiny_list AS list,
  NULL::app.tiny_amount[] AS amounts,
  NULL::app.tiny_pair AS pair,
  NULL::app.tiny_pair[] AS pairs,
  NULL::app.tiny_span AS span,
  NULL::app.hstore AS attrs,
  NULL::elsewhere.citext AS email,
  NULL::elsewhere.citext[] AS emails,
  NULL::app.tiny_table AS entry,
  NULL::integer AS n,
  NULL::text AS name
WHERE false;

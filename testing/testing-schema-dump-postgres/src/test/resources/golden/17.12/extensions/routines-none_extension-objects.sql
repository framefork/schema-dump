CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app.pair AS (
  a app.tiny_state,
  b app.tiny_amount,
  c app.tiny_pair,
  d app.hstore
);

CREATE TYPE app.tiny_pair AS (
  a app.tiny_state,
  b app.tiny_amount
);

CREATE TYPE app.tiny_state AS ENUM ('a', 'b');
COMMENT ON TYPE app.tiny_state IS 'of the extension';

CREATE TYPE app_reporting.tiny_state AS ENUM ('x');

CREATE DOMAIN app.own AS app.tiny_amount
  CONSTRAINT own_check CHECK (((VALUE)::numeric < (9)::numeric));

CREATE DOMAIN app.tiny_amount AS numeric(7,2) NOT NULL
  CONSTRAINT tiny_amount_check CHECK ((VALUE > (0)::numeric));

CREATE DOMAIN app.tiny_list AS integer[];

CREATE DOMAIN app.tiny_over AS app.tiny_amount;

CREATE SEQUENCE app.tiny_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.tiny_table_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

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

CREATE TABLE app.tiny_rowtype (
  id integer,
  amount app.tiny_amount,
  matrix integer[][]
);

CREATE TABLE app.tiny_table (
  id integer NOT NULL DEFAULT nextval('app.tiny_table_id_seq'::regclass),
  code text NOT NULL,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  amount app.tiny_amount,
  CONSTRAINT tiny_table_pkey PRIMARY KEY (id),
  CONSTRAINT tiny_table_code_key UNIQUE (code)
);
CREATE INDEX tiny_index ON app.tiny_table USING btree (amount);
COMMENT ON TABLE app.tiny_table IS 'of the extension';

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

-- @column id integer
-- @column amount app.tiny_amount
CREATE MATERIALIZED VIEW app.tiny_stored AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::app.tiny_amount AS amount
WHERE false;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app._rows AS ENUM ('x');

-- @array-type app.rows _rows_1
CREATE TYPE app.of_rows AS (
  one app.rows,
  several app.rows[],
  domain app.over_rows
);

CREATE TYPE app.state AS ENUM ('new', 'paid');

CREATE DOMAIN app.code AS character varying(9) NOT NULL;

CREATE DOMAIN app.over_rows AS app.rows;

-- @not-generated
CREATE DOMAIN elsewhere.amount AS numeric(7,3) NOT NULL;

CREATE SEQUENCE app.defaults_id_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE TABLE app.customer (
  id integer NOT NULL,
  name character varying(20) NOT NULL DEFAULT 'x'::character varying,
  total numeric(8,2),
  at timestamp(3) with time zone,
  tags text[][],
  state app.state DEFAULT 'new'::app.state,
  code app.code,
  wait interval day to second(2),
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

-- @array-type app.rows _rows_1
CREATE TABLE app_reporting.of_rows (
  one app.rows,
  several app.rows[],
  domain app.over_rows,
  composite app.of_rows,
  plain app.plain
);

CREATE TABLE app_reporting.of_stored_rows (
  one app_reporting.stored_rows
);

-- @column "select" integer
-- @column "with space" character varying(20)
CREATE VIEW app."View; 'x' ""y""" AS
/* body not dumped */
SELECT
  NULL::integer AS "select",
  NULL::character varying(20) AS "with space"
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.a_view_over_a_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::timestamp(3) with time zone AS at,
  NULL::text[] AS tags,
  NULL::app.state AS state,
  NULL::app.code AS code,
  NULL::interval day to second(2) AS wait
WHERE false;

-- @column alter integer
-- @column comment character varying(20)
CREATE VIEW app.aliases AS
/* body not dumped */
SELECT
  NULL::integer AS alter,
  NULL::character varying(20) AS comment
WHERE false;

-- @column state app.state
-- @column many bigint
-- @column total numeric
-- @column average numeric(8,3)
-- @column latest timestamp with time zone
-- @column names character varying[]
-- @column windowed bigint
CREATE VIEW app.computed AS
/* body not dumped */
SELECT
  NULL::app.state AS state,
  NULL::bigint AS many,
  NULL::numeric AS total,
  NULL::numeric(8,3) AS average,
  NULL::timestamp with time zone AS latest,
  NULL::character varying[] AS names,
  NULL::bigint AS windowed
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column state app.state
CREATE VIEW app.defaults AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::app.state AS state
WHERE false;
ALTER VIEW app.defaults ALTER COLUMN id SET DEFAULT nextval('app.defaults_id_seq'::regclass);
ALTER VIEW app.defaults ALTER COLUMN name SET DEFAULT 
CASE
    WHEN (CURRENT_USER = 'x'::name) THEN 'a'::text
    ELSE 'it''s; b'::text
END;
ALTER VIEW app.defaults ALTER COLUMN state SET DEFAULT 'paid'::app.state;

-- @column a text
-- @column b text
-- @column c text
-- @column "AS" text
-- @column d text
-- @column e integer
-- @column f numeric
-- @column g integer[]
-- @column h jsonb
-- @column i integer
CREATE VIEW app.literals AS
/* body not dumped */
SELECT
  NULL::text AS a,
  NULL::text AS b,
  NULL::text AS c,
  NULL::text AS "AS",
  NULL::text AS d,
  NULL::integer AS e,
  NULL::numeric AS f,
  NULL::integer[] AS g,
  NULL::jsonb AS h,
  NULL::integer AS i
WHERE false;

-- @column deep integer
CREATE VIEW app.nested AS
/* body not dumped */
SELECT
  NULL::integer AS deep
WHERE false;

-- @column a double precision
-- @column b boolean
-- @column c double precision
-- @column d integer
-- @column e integer
-- @column f boolean
-- @column g text
-- @column h integer
-- @column i text
-- @column j boolean
-- @column k integer
CREATE VIEW app.operators AS
/* body not dumped */
SELECT
  NULL::double precision AS a,
  NULL::boolean AS b,
  NULL::double precision AS c,
  NULL::integer AS d,
  NULL::integer AS e,
  NULL::boolean AS f,
  NULL::text AS g,
  NULL::integer AS h,
  NULL::text AS i,
  NULL::boolean AS j,
  NULL::integer AS k
WHERE false;

-- @column id integer
CREATE VIEW app.options AS
/* body not dumped */
SELECT
  NULL::integer AS id
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.over_stored AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::timestamp(3) with time zone AS at,
  NULL::text[] AS tags,
  NULL::app.state AS state,
  NULL::app.code AS code,
  NULL::interval day to second(2) AS wait
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.plain AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::timestamp(3) with time zone AS at,
  NULL::text[] AS tags,
  NULL::app.state AS state,
  NULL::app.code AS code,
  NULL::interval day to second(2) AS wait
WHERE false;
COMMENT ON VIEW app.plain IS 'it''s; a view';
COMMENT ON COLUMN app.plain.name IS 'a column of a view';

-- @column n integer
-- @column large boolean
CREATE VIEW app.recursive AS
/* body not dumped */
SELECT
  NULL::integer AS n,
  NULL::boolean AS large
WHERE false;

-- @column a integer
-- @column "B c" character varying(20)
-- @column "quo""te" numeric(8,2)
-- @column "it's; -- x" app.state
CREATE VIEW app.renamed AS
/* body not dumped */
SELECT
  NULL::integer AS a,
  NULL::character varying(20) AS "B c",
  NULL::numeric(8,2) AS "quo""te",
  NULL::app.state AS "it's; -- x"
WHERE false;

-- @column id integer
-- @column name character varying(20)
CREATE VIEW app.rows AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name
WHERE false;

-- @column id integer
CREATE VIEW app.united AS
/* body not dumped */
SELECT
  NULL::integer AS id
WHERE false;

-- @column create_ integer
-- @column comment character varying
CREATE VIEW app.united_more AS
/* body not dumped */
SELECT
  NULL::integer AS create_,
  NULL::character varying AS comment
WHERE false;

-- @column x integer
-- @column y text
CREATE VIEW app.valued AS
/* body not dumped */
SELECT
  NULL::integer AS x,
  NULL::text AS y
WHERE false;

-- @no-columns
CREATE VIEW app.without_columns AS
/* body not dumped */
SELECT
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
-- @column amount elsewhere.amount
CREATE VIEW app_reporting.over_other_schema AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::timestamp(3) with time zone AS at,
  NULL::text[] AS tags,
  NULL::app.state AS state,
  NULL::app.code AS code,
  NULL::interval day to second(2) AS wait,
  NULL::elsewhere.amount AS amount
WHERE false;

-- @array-type app.rows _rows_1
-- @column one app.rows
-- @column several app.rows[]
-- @column domain app.over_rows
-- @column composite app.of_rows
-- @column plain app.plain
CREATE VIEW app_reporting.over_rows AS
/* body not dumped */
SELECT
  NULL::app.rows AS one,
  NULL::app.rows[] AS several,
  NULL::app.over_rows AS domain,
  NULL::app.of_rows AS composite,
  NULL::app.plain AS plain
WHERE false;

-- @column other smallint
CREATE VIEW app_reporting.plain AS
/* body not dumped */
SELECT
  NULL::smallint AS other
WHERE false;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE MATERIALIZED VIEW app.stored AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(20) AS name,
  NULL::numeric(8,2) AS total,
  NULL::timestamp(3) with time zone AS at,
  NULL::text[] AS tags,
  NULL::app.state AS state,
  NULL::app.code AS code,
  NULL::interval day to second(2) AS wait
WHERE false;
CREATE INDEX stored_expression ON app.stored USING btree (upper((name)::text));
CREATE UNIQUE INDEX stored_id ON app.stored USING btree (id);
CREATE INDEX stored_name ON app.stored USING btree (name DESC, id);
COMMENT ON MATERIALIZED VIEW app.stored IS 'a materialized view';
COMMENT ON COLUMN app.stored.state IS 'a column of a materialized view';

-- @array-type app.rows _rows_1
-- @column one app.rows
-- @column several app.rows[]
-- @column domain app.over_rows
-- @column composite app.of_rows
-- @column plain app.plain
CREATE MATERIALIZED VIEW app_reporting.stored_rows AS
/* body not dumped */
SELECT
  NULL::app.rows AS one,
  NULL::app.rows[] AS several,
  NULL::app.over_rows AS domain,
  NULL::app.of_rows AS composite,
  NULL::app.plain AS plain
WHERE false;

-- @column id integer
-- @column at timestamp(3) with time zone
-- @column state app.state
CREATE MATERIALIZED VIEW app_reporting.stored_twice AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::timestamp(3) with time zone AS at,
  NULL::app.state AS state
WHERE false;

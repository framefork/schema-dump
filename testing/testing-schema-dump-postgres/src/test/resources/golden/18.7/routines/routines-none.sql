CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app._odd AS ENUM ('a');

CREATE TYPE app.address AS (
  street text,
  zip character varying(10),
  state app.state,
  amount app.amount,
  tags text[],
  matrix integer[][],
  required app.required,
  texts app.texts,
  at timestamp(3) with time zone,
  took interval minute to second(2)
);

CREATE TYPE app."default" AS ENUM ('a');

CREATE TYPE app.hostile AS ENUM ('it''s');

CREATE TYPE app.language AS (
  a integer
);

CREATE TYPE app.odd AS ENUM ('b');

CREATE TYPE app.state AS ENUM ('new', 'paid');

CREATE TYPE app.with_view AS (
  v app.customer_view
);

CREATE DOMAIN app.amount AS integer
  CONSTRAINT amount_check CHECK ((VALUE > 0));

CREATE DOMAIN app.required AS numeric(8,3) NOT NULL;

CREATE DOMAIN app.texts AS character varying(4)[];

CREATE SEQUENCE app.customer_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app."both" (
  i integer,
  j integer
);

CREATE TABLE app.customer (
  id integer NOT NULL DEFAULT nextval('app.customer_id_seq'::regclass),
  name character varying(50) NOT NULL DEFAULT 'x'::character varying,
  total numeric(12,2),
  state app.state,
  amount app.amount,
  address app.address,
  tags text[],
  matrix integer[][],
  states app.state[],
  at timestamp(3) with time zone,
  required app.required,
  texts app.texts,
  day date,
  bits bit(4),
  vector int2vector,
  twice integer GENERATED ALWAYS AS ((1 + 1)) STORED,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

CREATE TABLE app.has_view (
  v app.customer_view,
  vs app.customer_view[]
);

CREATE TABLE app.scalar_too (
  i integer
);

CREATE TABLE app.with_range (
  span app.span,
  spans app.spans,
  spans_array app.span[],
  hidden elsewhere.hidden
);

-- @column id integer
-- @column name character varying(50)
-- @column matrix integer[]
-- @column required app.required
CREATE VIEW app.customer_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(50) AS name,
  NULL::integer[] AS matrix,
  NULL::app.required AS required
WHERE false;
ALTER VIEW app.customer_view ALTER COLUMN id SET DEFAULT 7;

-- @column id integer
-- @column name character varying(50)
CREATE MATERIALIZED VIEW app.customer_stored AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(50) AS name
WHERE false;

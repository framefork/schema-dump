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

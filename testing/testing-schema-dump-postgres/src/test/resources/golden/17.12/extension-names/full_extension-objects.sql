CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app.tiny_pair AS (
  a app.tiny_state,
  b app.tiny_amount
);

CREATE TYPE app.tiny_span AS RANGE (SUBTYPE = double precision, MULTIRANGE_TYPE_NAME = app.tiny_span_multirange);

CREATE TYPE app.tiny_state AS ENUM ('a', 'b');
COMMENT ON TYPE app.tiny_state IS 'of the extension';

CREATE DOMAIN app.tiny_amount AS numeric(7,2) NOT NULL
  CONSTRAINT tiny_amount_check CHECK ((VALUE > (0)::numeric));

CREATE DOMAIN app.tiny_list AS integer[];

CREATE DOMAIN app.tiny_over AS app.tiny_amount;

CREATE SEQUENCE app.tiny_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.tiny_table_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app.tiny_note (
  entry integer NOT NULL,
  CONSTRAINT tiny_note_pkey PRIMARY KEY (entry)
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

CREATE FUNCTION app.tiny_as_table() RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.tiny_call(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.tiny_call(integer) IS 'of the extension';

CREATE FUNCTION app.tiny_note() RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.tiny_note() IS 'of the extension';

CREATE FUNCTION app.tiny_rows(a integer) RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

-- @returns integer
CREATE AGGREGATE app.tiny_total(integer) (SFUNC = pg_catalog.int4pl, STYPE = integer);

CREATE FUNCTION app.tiny_touch() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NEW; END$function$;

CREATE FUNCTION app.tiny_view(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE PROCEDURE app.tiny_run()
 LANGUAGE sql
AS $procedure$SELECT 1$procedure$;

-- @column id integer
-- @column amount app.tiny_amount
CREATE VIEW app.tiny_view AS
 SELECT id,
    amount
   FROM app.tiny_table;

-- @column id integer
-- @column amount app.tiny_amount
CREATE MATERIALIZED VIEW app.tiny_stored AS
 SELECT id,
    amount
   FROM app.tiny_table;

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

CREATE TYPE app.reported AS RANGE (SUBTYPE = app.required, MULTIRANGE_TYPE_NAME = app_reporting.reported_multi);

CREATE TYPE app.span AS RANGE (SUBTYPE = double precision, MULTIRANGE_TYPE_NAME = app.spans);

CREATE TYPE app.state AS ENUM ('new', 'paid');

CREATE TYPE app.with_view AS (
  v app.customer_view
);

CREATE TYPE app_reporting.ids AS RANGE (SUBTYPE = bigint, MULTIRANGE_TYPE_NAME = app_reporting.ids_multirange);

-- @not-generated
CREATE TYPE elsewhere.pair AS (
  a elsewhere.number,
  b integer[],
  c elsewhere.code
);

CREATE DOMAIN app.amount AS integer
  CONSTRAINT amount_check CHECK ((VALUE > 0));

CREATE DOMAIN app.required AS numeric(8,3) NOT NULL;

CREATE DOMAIN app.texts AS character varying(4)[];

-- @not-generated
CREATE DOMAIN elsewhere.number AS numeric(5,1) NOT NULL;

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

-- @not-generated
CREATE TABLE elsewhere.place (
  id integer NOT NULL DEFAULT nextval('elsewhere.place_id_seq'::regclass),
  number elsewhere.number,
  matrix integer[][],
  required app.required
);

CREATE FUNCTION app."Mixed Case"("A b" integer, "c,(" text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.addresses() RETURNS SETOF app.address LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.any_text(VARIADIC "any") RETURNS text LANGUAGE internal AS $$any_in$$;

CREATE FUNCTION app.arrays(a integer[], b text[], c app.state[], d app.address[], e app.amount[], f app.customer[], g integer[]) RETURNS app.state[] LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.atomic(a integer, m app.state DEFAULT 'new'::app.state, t text DEFAULT 'x)
 RETURNS text
 LANGUAGE y'::text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.atomic_return(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns numeric
CREATE AGGREGATE app.average(numeric) (SFUNC = pg_catalog.numeric_avg_accum, STYPE = internal, FINALFUNC = pg_catalog.numeric_avg);

CREATE FUNCTION app."both"(x integer) RETURNS TABLE(a integer) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.class("int" integer, "select" text, language text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.crlf_body() RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.customer_views() RETURNS SETOF app.customer_view LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.customers(a app.state) RETURNS SETOF app.customer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.customers_stored() RETURNS SETOF app.customer_stored LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.defaults(a integer DEFAULT 5, b text DEFAULT 'x, y) DEFAULT'::text, c timestamp with time zone DEFAULT now(), d integer[] DEFAULT ARRAY[1, 2], e text DEFAULT 'a\b'::text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.domains() RETURNS SETOF app.amount LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.double(a double precision, double double precision, "time" time without time zone) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @array-type app.odd _odd_1
CREATE FUNCTION app.enum_arrays() RETURNS SETOF app.odd[] LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.enum_default(a app.hostile DEFAULT 'it''s'::app.hostile, b integer DEFAULT CASE WHEN (CURRENT_USER = 'x'::name) THEN 1 ELSE 2 END, c text DEFAULT 'x
 LANGUAGE y'::text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.enums() RETURNS SETOF app.state LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.event() RETURNS event_trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.f234567890123456789012345678901234567890123456789012345678901ab(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.hostile_body(a app.state) RETURNS app.state LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.inout1(INOUT a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.inout2(INOUT a integer, INOUT b text) RETURNS record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.inout_customers(INOUT c app.customer) RETURNS SETOF app.customer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.inout_records(INOUT a integer, INOUT b text) RETURNS SETOF record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.inout_rows(INOUT a integer DEFAULT 4) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.int_arrays() RETURNS SETOF integer[] LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 1
CREATE FUNCTION app.mixed() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 3
CREATE FUNCTION app.mixed(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 4
CREATE FUNCTION app.mixed(b text) RETURNS SETOF text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.nothing() RETURNS void LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.numerics() RETURNS SETOF numeric LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app."odd;fn(x)"(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_composite(a app.address, INOUT b app.address) RETURNS app.address LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_default(a app."default" DEFAULT 'a'::app."default", "default" app."default" DEFAULT 'a'::app."default") RETURNS app."default" LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_domain(a app.amount, b app.texts) RETURNS app.amount LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_enum(a app.state) RETURNS app.state LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_hidden(a elsewhere.code, b elsewhere.number, c elsewhere.place) RETURNS elsewhere.pair LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_range(a app.span, b app.spans) RETURNS app.span LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_row(a app.customer) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.of_views(a app.customer_view, b app.customer_stored, c app.customer_view[], OUT d app.customer_view) RETURNS app.customer_view LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.only_trigger() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.out1(a integer, OUT b text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.out2(a integer, OUT b text, OUT c app.state) RETURNS record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.out_between(a integer, OUT b integer, c integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.out_rows(OUT a integer) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 5
-- @returns numeric
CREATE AGGREGATE app.over(app.required) (SFUNC = pg_catalog.numeric_add, STYPE = numeric);

-- @overload 1
CREATE FUNCTION app.over(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 3
CREATE FUNCTION app.over(a integer, b integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE FUNCTION app.over(a text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 4
CREATE FUNCTION app.over_rows(ab date) RETURNS date LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 3
-- @table
CREATE FUNCTION app.over_rows(a_b date, c date) RETURNS TABLE(z date) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE FUNCTION app.over_rows("A" integer) RETURNS TABLE(x integer) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 1
CREATE FUNCTION app.over_rows(b text) RETURNS TABLE(y text) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.pairs() RETURNS SETOF elsewhere.pair LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.place_views() RETURNS SETOF elsewhere.place_view LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.places() RETURNS SETOF elsewhere.place LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.poly(a anyelement, b anyarray) RETURNS anyelement LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns bigint
CREATE AGGREGATE app.ranked(VARIADIC "any") (SFUNC = pg_catalog.ordered_set_transition_multi, STYPE = internal, FINALFUNC = pg_catalog.rank_final);

CREATE FUNCTION app.records(OUT a integer, OUT b text) RETURNS SETOF record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.returns_composite() RETURNS app.address LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @array-type app.odd _odd_1
CREATE FUNCTION app.returns_language(a app.odd[], b app._odd[]) RETURNS app.language LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.returns_row() RETURNS app.customer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.returns_timestamp() RETURNS timestamp without time zone LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.returns_view() RETURNS app.customer_view LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns bigint
CREATE AGGREGATE app.row_count(*) (SFUNC = pg_catalog.int8inc, STYPE = bigint, INITCOND = '0');

CREATE FUNCTION app.rows(a integer) RETURNS TABLE(x integer, y character varying, z numeric, m app.state, d app.amount, ad app.address, arr integer[], ts timestamp with time zone, i interval, l time without time zone[]) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.rows_of_one_column(a integer) RETURNS TABLE(q app.required) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.rows_of_views(a app.customer_view) RETURNS TABLE(v app.customer_view, s app.customer_stored, vs app.customer_view[]) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.scalar(a integer, b text) RETURNS numeric LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.scalar_too() RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.scalars(n integer DEFAULT 3) RETURNS SETOF bigint LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.shared_name(a integer) RETURNS TABLE(a integer) LANGUAGE internal AS $$any_in$$;

CREATE FUNCTION app.shared_out(a integer, OUT a integer) RETURNS integer LANGUAGE internal AS $$any_in$$;

-- @overload 3
CREATE FUNCTION app.span(a text) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.state_step(s integer[], a app.state, b text) RETURNS integer[] LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns integer[]
CREATE AGGREGATE app.states(a app.state, b text) (SFUNC = app.state_step, STYPE = integer[]);

CREATE FUNCTION app.t234567890123456789012345678901234567890123456789012345678901ab(a integer) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.timestamps() RETURNS SETOF timestamp without time zone LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns integer
CREATE AGGREGATE app.total(integer) (SFUNC = pg_catalog.int4pl, STYPE = integer, INITCOND = '0');

CREATE FUNCTION app.types(a timestamp without time zone, b timestamp with time zone, c interval, d numeric, e bit, g bytea, h json, i uuid, j character, k xml, l time without time zone, n date, o real, p "char", q name, r oid, s regclass, u inet, v money, w point, x int4range, y tsvector, z time with time zone[], aa int2vector, bb bit varying, cc character, dd interval) RETURNS jsonb LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.undefined() RETURNS record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.undefined_records() RETURNS SETOF record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.unnamed(integer, text, timestamp with time zone, character varying, double precision) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.unnamed_defaults(integer, text DEFAULT 'x'::text, "char" DEFAULT 'c'::"char", app.state DEFAULT 'new'::app.state, double precision DEFAULT 1, timestamp with time zone DEFAULT now(), VARIADIC integer[] DEFAULT '{}'::integer[]) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.unnamed_out(integer, OUT text, OUT integer) RETURNS record LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.unnamed_step(numeric, numeric, double precision DEFAULT 1) RETURNS numeric LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @returns numeric
CREATE AGGREGATE app.unnamed_total(numeric, double precision) (SFUNC = app.unnamed_step, STYPE = numeric);

CREATE FUNCTION app."variadic"(a integer, VARIADIC b text[]) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.vectors() RETURNS SETOF int2vector LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.win() RETURNS bigint LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 1
CREATE FUNCTION app.with_trigger() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE FUNCTION app.with_trigger(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app_reporting.addresses() RETURNS SETOF app.address LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app_reporting.customers() RETURNS SETOF app.customer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app_reporting.over(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.atomic_empty() LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.atomic_procedure(a integer) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE PROCEDURE app.mixed(c date) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 4
CREATE PROCEDURE app.over(a date) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.run() LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.run_default(a integer DEFAULT 3, VARIADIC v integer[] DEFAULT '{}'::integer[]) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.run_inout(a integer, INOUT b text) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.run_out(a integer, OUT b text, OUT c integer) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 1
CREATE PROCEDURE app.run_over(a integer) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
CREATE PROCEDURE app.run_over(a text) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE PROCEDURE app.run_unnamed(integer, INOUT text DEFAULT 'x'::text, INOUT app.amount DEFAULT 3) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;
COMMENT ON PROCEDURE app.run_unnamed(integer, text, app.amount) IS 'without names';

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
-- @column number elsewhere.number
-- @not-generated
CREATE VIEW elsewhere.place_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::elsewhere.number AS number
WHERE false;

-- @column id integer
-- @column name character varying(50)
CREATE MATERIALIZED VIEW app.customer_stored AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::character varying(50) AS name
WHERE false;

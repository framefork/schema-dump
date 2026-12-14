SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE EXTENSION IF NOT EXISTS cube WITH SCHEMA app;

CREATE EXTENSION IF NOT EXISTS hstore WITH SCHEMA app;

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA app;

CREATE EXTENSION IF NOT EXISTS tiny WITH SCHEMA app;

CREATE SCHEMA IF NOT EXISTS elsewhere;
CREATE EXTENSION IF NOT EXISTS citext WITH SCHEMA elsewhere;

CREATE TYPE app.pair AS (
  a app.tiny_state,
  b app.tiny_amount,
  c app.tiny_pair,
  d app.hstore
);

CREATE TYPE app_reporting.tiny_state AS ENUM ('x');

CREATE DOMAIN app.own AS app.tiny_amount
  CONSTRAINT own_check CHECK (((VALUE)::numeric < (9)::numeric));

CREATE TABLE app.child (
  more integer
) INHERITS (app.tiny_table);
ALTER TABLE ONLY app.child ALTER COLUMN id SET NOT NULL;
ALTER TABLE ONLY app.child ALTER COLUMN id SET DEFAULT nextval('app.tiny_table_id_seq'::regclass);
ALTER TABLE ONLY app.child ALTER COLUMN code SET NOT NULL;
ALTER TABLE ONLY app.child ALTER COLUMN state SET DEFAULT 'a'::app.tiny_state;

CREATE TABLE app.svals (
  entry integer NOT NULL,
  CONSTRAINT svals_pkey PRIMARY KEY (entry)
);

CREATE TABLE app.tiny_as_table (
  entry integer NOT NULL,
  CONSTRAINT tiny_as_table_pkey PRIMARY KEY (entry)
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
  CONSTRAINT uses_email_key UNIQUE (email)
);
CREATE INDEX uses_name ON app.uses USING gin (name app.gin_trgm_ops);

CREATE TABLE app_reporting.tiny_table (
  id integer NOT NULL,
  CONSTRAINT tiny_table_pkey PRIMARY KEY (id)
);

ALTER TABLE app.uses ADD CONSTRAINT uses_owner_fkey FOREIGN KEY (owner) REFERENCES app.tiny_table(id);

CREATE FUNCTION app.each(z integer) RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.row_pairs() RETURNS SETOF app.tiny_pair
 LANGUAGE sql
AS $function$SELECT NULL::app.tiny_pair$function$;

CREATE FUNCTION app.row_states() RETURNS SETOF app.tiny_state
 LANGUAGE sql
AS $function$SELECT 'a'::app.tiny_state$function$;

CREATE FUNCTION app.row_types() RETURNS SETOF app.tiny_rowtype
 LANGUAGE sql
AS $function$SELECT * FROM app.tiny_rowtype$function$;

CREATE FUNCTION app.row_views() RETURNS SETOF app.tiny_view
 LANGUAGE sql
AS $function$SELECT * FROM app.tiny_view$function$;

CREATE FUNCTION app.similarity(a integer, b integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.takes(a app.tiny_state, b app.tiny_amount, c app.tiny_pair, d app.tiny_table, e app.hstore, f app.tiny_view) RETURNS app.tiny_amount
 LANGUAGE sql
AS $function$SELECT b$function$;

CREATE FUNCTION app.tiny_call(a text) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.tiny_rows(z date) RETURNS SETOF date
 LANGUAGE sql
AS $function$SELECT z$function$;

CREATE FUNCTION app.tiny_rows(zz text) RETURNS SETOF text
 LANGUAGE sql
AS $function$SELECT zz$function$;

CREATE FUNCTION app.tiny_touch(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE VIEW app.of_uses AS
 SELECT id,
    owner,
    state,
    states,
    amount,
    over,
    list,
    amounts,
    pair,
    pairs,
    span,
    attrs,
    email,
    emails,
    entry,
    n,
    name,
    app.similarity(name, 'x'::text) AS s
   FROM app.uses;

CREATE MATERIALIZED VIEW app.stored_uses AS
 SELECT id,
    owner,
    state,
    states,
    amount,
    over,
    list,
    amounts,
    pair,
    pairs,
    span,
    attrs,
    email,
    emails,
    entry,
    n,
    name
   FROM app.uses;

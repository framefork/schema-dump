SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.checked (
  id integer NOT NULL,
  amount integer,
  CONSTRAINT checked_pkey PRIMARY KEY (id)
);

CREATE TABLE app.person (
  id integer NOT NULL,
  first text,
  last text,
  CONSTRAINT person_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.full_name(app.person) RETURNS text
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT $1.first || ' ' || $1.last $function$;

CREATE INDEX person_full_name ON app.person USING btree (app.full_name(person.*));

CREATE FUNCTION app.ok(app.checked) RETURNS boolean
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT $1.amount >= 0 $function$;

ALTER TABLE app.checked ADD CONSTRAINT checked_ok CHECK (app.ok(checked.*));

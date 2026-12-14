SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.person (
  id integer NOT NULL,
  first text,
  CONSTRAINT person_pkey PRIMARY KEY (id)
);

CREATE MATERIALIZED VIEW app.zmat AS
 SELECT count(*) AS n
   FROM app.person;

CREATE FUNCTION app.norm(text) RETURNS text
 LANGUAGE sql
 IMMUTABLE
/*$body$*/
BEGIN ATOMIC
 SELECT ($1 || (( SELECT zmat.n
            FROM app.zmat))::text);
END
/*$body$*/;

CREATE MATERIALIZED VIEW app.mat AS
 SELECT id,
    first
   FROM app.person;
CREATE INDEX mat_norm_idx ON app.mat USING btree (app.norm(first));

CREATE FUNCTION app.mat_key(app.mat) RETURNS text
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT $1.first $function$;

CREATE INDEX mat_key_idx ON app.mat USING btree (app.mat_key(mat.*));

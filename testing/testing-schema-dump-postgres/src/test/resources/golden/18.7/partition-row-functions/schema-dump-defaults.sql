SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS other;

CREATE TABLE app.ev (
  id integer NOT NULL,
  k integer NOT NULL,
  v text
) PARTITION BY LIST (k);

CREATE FUNCTION other.key(app.ev) RETURNS text
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT lower($1.v) $function$;

CREATE INDEX ev_key_idx ON app.ev USING btree (other.key(ROW(id, k, v)::app.ev));

CREATE UNIQUE INDEX ev_uq ON app.ev USING btree (k, id, other.key(ROW(id, k, v)::app.ev));

CREATE FUNCTION other.ok(app.ev) RETURNS boolean
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT $1.id > 0 $function$;

CREATE TABLE app.aa_2 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text,
  CONSTRAINT aa_own CHECK ((other.ok(ROW(id, k, v)::app.ev) AND (id < 100)))
);
CREATE INDEX aa_own_idx ON app.aa_2 USING btree (other.key(ROW(id, k, v)::app.ev), v);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.aa_2 FOR VALUES IN (2);

CREATE TABLE app.ev_1 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text
) PARTITION BY LIST (id);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.ev_1 FOR VALUES IN (1);

CREATE TABLE app.ev_1_1 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text
);
ALTER TABLE ONLY app.ev_1 ATTACH PARTITION app.ev_1_1 FOR VALUES IN (1);

CREATE TABLE app.zz_3 (
  v text,
  k integer NOT NULL,
  id integer NOT NULL
);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.zz_3 FOR VALUES IN (3);

ALTER TABLE app.ev ADD CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev));

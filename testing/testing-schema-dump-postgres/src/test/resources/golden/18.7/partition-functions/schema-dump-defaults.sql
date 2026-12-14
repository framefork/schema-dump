SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS other;

CREATE FUNCTION other.key(text) RETURNS text
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT lower($1) $function$;

CREATE FUNCTION other.ok(integer) RETURNS boolean
 LANGUAGE sql
 IMMUTABLE
AS $function$ SELECT $1 > 0 $function$;

CREATE TABLE app.ev (
  id integer NOT NULL,
  k integer NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(id))
) PARTITION BY LIST (k);
CREATE INDEX ev_key_idx ON ONLY app.ev USING btree (other.key(v));
CREATE UNIQUE INDEX ev_uq ON ONLY app.ev USING btree (k, id, other.key(v));

CREATE TABLE app.aa_2 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(id))
);
CREATE UNIQUE INDEX aa_2_k_id_key_idx ON app.aa_2 USING btree (k, id, other.key(v));
CREATE INDEX aa_2_key_idx ON app.aa_2 USING btree (other.key(v));
ALTER TABLE ONLY app.ev ATTACH PARTITION app.aa_2 FOR VALUES IN (2);

CREATE TABLE app.ev_1 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(id))
) PARTITION BY LIST (id);
CREATE UNIQUE INDEX ev_1_k_id_key_idx ON ONLY app.ev_1 USING btree (k, id, other.key(v));
CREATE INDEX ev_1_key_idx ON ONLY app.ev_1 USING btree (other.key(v));
ALTER TABLE ONLY app.ev ATTACH PARTITION app.ev_1 FOR VALUES IN (1);

CREATE TABLE app.ev_1_1 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  k integer CONSTRAINT ev_k_not_null NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(id))
);
CREATE UNIQUE INDEX ev_1_1_k_id_key_idx ON app.ev_1_1 USING btree (k, id, other.key(v));
CREATE INDEX ev_1_1_key_idx ON app.ev_1_1 USING btree (other.key(v));
ALTER TABLE ONLY app.ev_1 ATTACH PARTITION app.ev_1_1 FOR VALUES IN (1);

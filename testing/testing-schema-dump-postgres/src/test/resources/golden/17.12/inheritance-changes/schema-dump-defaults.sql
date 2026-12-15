SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.zz_p1 (
  a integer NOT NULL,
  b text DEFAULT 'x'::text
);

CREATE TABLE app.late (
  a integer NOT NULL,
  b text,
  z integer
) INHERITS (app.zz_p1);
ALTER TABLE ONLY app.late ALTER COLUMN b DROP DEFAULT;

CREATE TABLE app.zz_p2 (
  a integer NOT NULL,
  c integer DEFAULT 7,
  CONSTRAINT zz_p2_pkey PRIMARY KEY (a)
);

CREATE TABLE app.aa_child (
  a integer NOT NULL DEFAULT 3,
  d integer
) INHERITS (app.zz_p1, app.zz_p2);
ALTER TABLE ONLY app.aa_child ALTER COLUMN c SET NOT NULL;
ALTER TABLE ONLY app.aa_child ALTER COLUMN c SET DEFAULT 9;

CREATE TABLE app.a_grand (
  e integer
) INHERITS (app.aa_child);

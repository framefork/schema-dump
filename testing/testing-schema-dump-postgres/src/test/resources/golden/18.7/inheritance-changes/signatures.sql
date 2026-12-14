CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.a_grand (
  a integer NOT NULL DEFAULT 3,
  b text DEFAULT 'x'::text,
  c integer NOT NULL DEFAULT 9,
  d integer,
  e integer
) INHERITS (app.aa_child);

CREATE TABLE app.aa_child (
  a integer NOT NULL DEFAULT 3,
  b text DEFAULT 'x'::text,
  c integer NOT NULL DEFAULT 9,
  d integer
) INHERITS (app.zz_p1, app.zz_p2);

CREATE TABLE app.late (
  a integer NOT NULL,
  b text,
  z integer
) INHERITS (app.zz_p1);

CREATE TABLE app.zz_p1 (
  a integer NOT NULL,
  b text DEFAULT 'x'::text
);

CREATE TABLE app.zz_p2 (
  a integer NOT NULL,
  c integer DEFAULT 7,
  CONSTRAINT zz_p2_pkey PRIMARY KEY (a)
);

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app.tiny_note (
  entry integer NOT NULL,
  CONSTRAINT tiny_note_pkey PRIMARY KEY (entry)
);

CREATE FUNCTION app.tiny_view(a integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

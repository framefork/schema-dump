CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE EXTENSION IF NOT EXISTS tiny WITH SCHEMA app;

CREATE TABLE app.tiny_note (
  entry integer NOT NULL,
  CONSTRAINT tiny_note_pkey PRIMARY KEY (entry)
);

CREATE FUNCTION app.tiny_view(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

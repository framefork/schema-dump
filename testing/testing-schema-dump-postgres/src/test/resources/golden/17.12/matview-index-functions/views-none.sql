CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.person (
  id integer NOT NULL,
  first text,
  CONSTRAINT person_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.mat_key(app.mat) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.norm(text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

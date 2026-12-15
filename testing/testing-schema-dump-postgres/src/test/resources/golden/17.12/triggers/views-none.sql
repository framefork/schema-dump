CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.item (
  id bigint NOT NULL,
  name text NOT NULL,
  touched timestamp with time zone,
  CONSTRAINT item_pkey PRIMARY KEY (id)
);

CREATE TABLE app.other (
  id bigint NOT NULL,
  touched timestamp with time zone,
  CONSTRAINT other_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.check_item() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.insert_item_name() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.touch() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

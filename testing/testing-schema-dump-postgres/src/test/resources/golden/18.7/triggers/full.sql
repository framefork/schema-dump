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

CREATE FUNCTION app.check_item() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NULL; END$function$;

CREATE FUNCTION app.insert_item_name() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN INSERT INTO app.item (id, name) VALUES (NEW.id, NEW.name); RETURN NEW; END$function$;

CREATE FUNCTION app.touch() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN NEW.touched = now(); RETURN NEW; END$function$;

-- @column id bigint
-- @column name text
CREATE VIEW app.item_names AS
 SELECT id,
    name
   FROM app.item;

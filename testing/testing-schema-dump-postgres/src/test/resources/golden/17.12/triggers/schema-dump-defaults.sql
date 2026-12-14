SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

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

CREATE VIEW app.item_names AS
 SELECT id,
    name
   FROM app.item;

CREATE TRIGGER a_enabled BEFORE INSERT OR UPDATE ON app.item FOR EACH ROW EXECUTE FUNCTION app.touch();
COMMENT ON TRIGGER a_enabled ON app.item IS 'keeps touched current';

CREATE TRIGGER b_disabled BEFORE UPDATE OF name ON app.item FOR EACH ROW WHEN ((old.name IS DISTINCT FROM new.name)) EXECUTE FUNCTION app.touch();
ALTER TABLE app.item DISABLE TRIGGER b_disabled;

CREATE TRIGGER c_replica AFTER DELETE ON app.item FOR EACH STATEMENT EXECUTE FUNCTION app.check_item();
ALTER TABLE app.item ENABLE REPLICA TRIGGER c_replica;

CREATE TRIGGER d_always AFTER TRUNCATE ON app.item FOR EACH STATEMENT EXECUTE FUNCTION app.check_item();
ALTER TABLE app.item ENABLE ALWAYS TRIGGER d_always;

CREATE CONSTRAINT TRIGGER e_constraint AFTER INSERT ON app.item DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION app.check_item();

CREATE TRIGGER insert_name INSTEAD OF INSERT ON app.item_names FOR EACH ROW EXECUTE FUNCTION app.insert_item_name();

CREATE TRIGGER a_enabled BEFORE UPDATE ON app.other FOR EACH ROW EXECUTE FUNCTION app.touch();

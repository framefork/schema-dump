-- Triggers in every firing state, a constraint trigger, a trigger on a view, and two triggers of one name on two tables.
CREATE SCHEMA app;

CREATE TABLE app.item (
  id bigint PRIMARY KEY,
  name text NOT NULL,
  touched timestamptz
);

CREATE TABLE app.other (
  id bigint PRIMARY KEY,
  touched timestamptz
);

CREATE VIEW app.item_names AS SELECT id, name FROM app.item;

CREATE FUNCTION app.touch() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN NEW.touched = now(); RETURN NEW; END$$;
CREATE FUNCTION app.check_item() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RETURN NULL; END$$;
CREATE FUNCTION app.insert_item_name() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN INSERT INTO app.item (id, name) VALUES (NEW.id, NEW.name); RETURN NEW; END$$;

CREATE TRIGGER a_enabled BEFORE INSERT OR UPDATE ON app.item FOR EACH ROW EXECUTE FUNCTION app.touch();
COMMENT ON TRIGGER a_enabled ON app.item IS 'keeps touched current';

CREATE TRIGGER b_disabled BEFORE UPDATE OF name ON app.item FOR EACH ROW WHEN (OLD.name IS DISTINCT FROM NEW.name) EXECUTE FUNCTION app.touch();
ALTER TABLE app.item DISABLE TRIGGER b_disabled;

CREATE TRIGGER c_replica AFTER DELETE ON app.item FOR EACH STATEMENT EXECUTE FUNCTION app.check_item();
ALTER TABLE app.item ENABLE REPLICA TRIGGER c_replica;

CREATE TRIGGER d_always AFTER TRUNCATE ON app.item FOR EACH STATEMENT EXECUTE FUNCTION app.check_item();
ALTER TABLE app.item ENABLE ALWAYS TRIGGER d_always;

CREATE CONSTRAINT TRIGGER e_constraint AFTER INSERT ON app.item DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION app.check_item();

CREATE TRIGGER insert_name INSTEAD OF INSERT ON app.item_names FOR EACH ROW EXECUTE FUNCTION app.insert_item_name();

CREATE TRIGGER a_enabled BEFORE UPDATE ON app.other FOR EACH ROW EXECUTE FUNCTION app.touch();

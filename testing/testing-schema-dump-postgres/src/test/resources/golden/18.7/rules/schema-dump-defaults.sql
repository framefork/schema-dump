SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.entry (
  id bigint NOT NULL,
  note text,
  CONSTRAINT entry_pkey PRIMARY KEY (id)
);

CREATE TABLE app.entry_log (
  id bigint,
  note text
);

CREATE VIEW app.entry_notes AS
 SELECT id,
    note
   FROM app.entry;

CREATE RULE log_insert AS
    ON INSERT TO app.entry DO  INSERT INTO app.entry_log (id, note)
  VALUES (new.id, new.note);
COMMENT ON RULE log_insert ON app.entry IS 'keeps a log of the inserts';

CREATE RULE no_delete AS
    ON DELETE TO app.entry DO INSTEAD NOTHING;
ALTER TABLE app.entry DISABLE RULE no_delete;

CREATE RULE update_note AS
    ON UPDATE TO app.entry_notes DO INSTEAD  UPDATE app.entry SET note = new.note
  WHERE (entry.id = old.id);

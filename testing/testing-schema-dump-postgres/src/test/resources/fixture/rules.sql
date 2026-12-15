-- Rules on a table, one of them disabled, and on a view.
CREATE SCHEMA app;

CREATE TABLE app.entry (
  id bigint PRIMARY KEY,
  note text
);

CREATE TABLE app.entry_log (
  id bigint,
  note text
);

CREATE RULE log_insert AS ON INSERT TO app.entry DO ALSO INSERT INTO app.entry_log (id, note) VALUES (NEW.id, NEW.note);
COMMENT ON RULE log_insert ON app.entry IS 'keeps a log of the inserts';

CREATE RULE no_delete AS ON DELETE TO app.entry DO INSTEAD NOTHING;
ALTER TABLE app.entry DISABLE RULE no_delete;

CREATE VIEW app.entry_notes AS SELECT id, note FROM app.entry;

CREATE RULE update_note AS ON UPDATE TO app.entry_notes DO INSTEAD UPDATE app.entry SET note = NEW.note WHERE id = OLD.id;

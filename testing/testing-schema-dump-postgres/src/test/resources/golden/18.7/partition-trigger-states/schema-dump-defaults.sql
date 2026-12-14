SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS parts;

CREATE TABLE app.ev (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
) PARTITION BY RANGE (day);

CREATE TABLE app.ev_default (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  kind text,
  day date CONSTRAINT ev_day_not_null NOT NULL
);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.ev_default DEFAULT;

CREATE TABLE parts.ev_2024 (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  kind text,
  day date CONSTRAINT ev_day_not_null NOT NULL
) PARTITION BY LIST (kind);
ALTER TABLE ONLY app.ev ATTACH PARTITION parts.ev_2024 FOR VALUES FROM ('2024-01-01') TO ('2025-01-01');

CREATE TABLE parts.ev_2024_a (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  kind text,
  day date CONSTRAINT ev_day_not_null NOT NULL
);
ALTER TABLE ONLY parts.ev_2024 ATTACH PARTITION parts.ev_2024_a FOR VALUES IN ('a');

CREATE TABLE parts.ev_2024_b (
  id integer CONSTRAINT ev_id_not_null NOT NULL,
  kind text,
  day date CONSTRAINT ev_day_not_null NOT NULL
);
ALTER TABLE ONLY parts.ev_2024 ATTACH PARTITION parts.ev_2024_b FOR VALUES IN ('b');

CREATE FUNCTION app.trg() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NEW; END$function$;

CREATE TRIGGER ev_row BEFORE INSERT OR UPDATE OF kind ON app.ev FOR EACH ROW WHEN ((new.kind IS NOT NULL)) EXECUTE FUNCTION app.trg();

ALTER TABLE ONLY app.ev_default ENABLE ALWAYS TRIGGER ev_row;

ALTER TABLE ONLY parts.ev_2024_a DISABLE TRIGGER ev_row;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS parts;

CREATE TABLE app.ev (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
) PARTITION BY RANGE (day);

CREATE TABLE app.ev_default (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.ev_default DEFAULT;

CREATE TABLE parts.ev_2024 (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
) PARTITION BY LIST (kind);
ALTER TABLE ONLY app.ev ATTACH PARTITION parts.ev_2024 FOR VALUES FROM ('2024-01-01') TO ('2025-01-01');

CREATE TABLE parts.ev_2024_a (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
);
ALTER TABLE ONLY parts.ev_2024 ATTACH PARTITION parts.ev_2024_a FOR VALUES IN ('a');

CREATE TABLE parts.ev_2024_b (
  id integer NOT NULL,
  kind text,
  day date NOT NULL
);
ALTER TABLE ONLY parts.ev_2024 ATTACH PARTITION parts.ev_2024_b FOR VALUES IN ('b');

CREATE FUNCTION app.trg() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

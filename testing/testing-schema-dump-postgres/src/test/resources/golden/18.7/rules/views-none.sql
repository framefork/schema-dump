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

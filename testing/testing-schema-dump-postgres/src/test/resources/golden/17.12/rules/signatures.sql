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

-- @column id bigint
-- @column note text
CREATE VIEW app.entry_notes AS
/* body not dumped */
SELECT
  NULL::bigint AS id,
  NULL::text AS note
WHERE false;

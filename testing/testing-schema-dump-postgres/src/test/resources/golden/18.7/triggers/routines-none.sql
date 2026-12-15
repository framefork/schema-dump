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

-- @column id bigint
-- @column name text
CREATE VIEW app.item_names AS
/* body not dumped */
SELECT
  NULL::bigint AS id,
  NULL::text AS name
WHERE false;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.person (
  id integer NOT NULL,
  first text,
  CONSTRAINT person_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.mat_key(app.mat) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.norm(text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @column id integer
-- @column first text
CREATE MATERIALIZED VIEW app.mat AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::text AS first
WHERE false;
CREATE INDEX mat_key_idx ON app.mat USING btree (app.mat_key(mat.*));
CREATE INDEX mat_norm_idx ON app.mat USING btree (app.norm(first));

-- @column n bigint
CREATE MATERIALIZED VIEW app.zmat AS
/* body not dumped */
SELECT
  NULL::bigint AS n
WHERE false;

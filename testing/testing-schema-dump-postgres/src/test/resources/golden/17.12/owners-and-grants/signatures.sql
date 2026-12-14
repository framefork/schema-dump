CREATE SCHEMA IF NOT EXISTS app;

CREATE TYPE app.state AS ENUM ('a', 'b');

CREATE DOMAIN app.amount AS integer
  CONSTRAINT amount_check CHECK ((VALUE >= 0));

CREATE SEQUENCE app.numbers AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.serials_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app.account (
  id bigint GENERATED ALWAYS AS IDENTITY NOT NULL,
  owner_name text NOT NULL,
  secret text,
  state app.state,
  amount app.amount,
  CONSTRAINT account_pkey PRIMARY KEY (id)
);

CREATE TABLE app.serials (
  id integer NOT NULL DEFAULT nextval('app.serials_id_seq'::regclass),
  CONSTRAINT serials_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.total() RETURNS bigint LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @column id bigint
-- @column owner_name text
CREATE VIEW app.account_names AS
/* body not dumped */
SELECT
  NULL::bigint AS id,
  NULL::text AS owner_name
WHERE false;

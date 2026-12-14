SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SEQUENCE app.numbers AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.serials_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TYPE app.state AS ENUM ('a', 'b');

CREATE DOMAIN app.amount AS integer
  CONSTRAINT amount_check CHECK ((VALUE >= 0));

CREATE TABLE app.account (
  id bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME app.account_id_seq START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 CACHE 1 NO CYCLE) NOT NULL,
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

ALTER SEQUENCE app.serials_id_seq OWNED BY app.serials.id;

CREATE FUNCTION app.total() RETURNS bigint
 LANGUAGE sql
AS $function$ SELECT count(*) FROM app.account $function$;

CREATE VIEW app.account_names AS
 SELECT id,
    owner_name
   FROM app.account;

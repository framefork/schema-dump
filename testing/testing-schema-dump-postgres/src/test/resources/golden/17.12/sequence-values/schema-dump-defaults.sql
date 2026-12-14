SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SEQUENCE app.not_called AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.numbered_id_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.used AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807 CACHE 10;

CREATE TABLE app.numbered (
  id bigint NOT NULL DEFAULT nextval('app.numbered_id_seq'::regclass),
  CONSTRAINT numbered_pkey PRIMARY KEY (id)
);

ALTER SEQUENCE app.numbered_id_seq OWNED BY app.numbered.id;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE SEQUENCE app_reporting.plain AS bigint START 1 INCREMENT 7 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app_reporting.serials_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app_reporting.serials (
  id integer NOT NULL DEFAULT nextval('serials_id_seq'::regclass),
  CONSTRAINT serials_pkey PRIMARY KEY (id)
);

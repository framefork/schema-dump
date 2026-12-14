SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;
ALTER SCHEMA app OWNER TO schema_dump_owner;

CREATE SEQUENCE app.numbers AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;
ALTER SEQUENCE app.numbers OWNER TO schema_dump_owner;

CREATE SEQUENCE app.serials_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;
ALTER SEQUENCE app.serials_id_seq OWNER TO schema_dump_owner;

CREATE TYPE app.state AS ENUM ('a', 'b');
ALTER TYPE app.state OWNER TO schema_dump_owner;

CREATE DOMAIN app.amount AS integer
  CONSTRAINT amount_check CHECK ((VALUE >= 0));
ALTER DOMAIN app.amount OWNER TO schema_dump_owner;

CREATE TABLE app.account (
  id bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME app.account_id_seq START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 CACHE 1 NO CYCLE) NOT NULL,
  owner_name text NOT NULL,
  secret text,
  state app.state,
  amount app.amount,
  CONSTRAINT account_pkey PRIMARY KEY (id)
);
ALTER TABLE app.account OWNER TO schema_dump_owner;
ALTER TABLE app.account ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.account FORCE ROW LEVEL SECURITY;

CREATE TABLE app.serials (
  id integer NOT NULL DEFAULT nextval('app.serials_id_seq'::regclass),
  CONSTRAINT serials_pkey PRIMARY KEY (id)
);
ALTER TABLE app.serials OWNER TO schema_dump_owner;

ALTER SEQUENCE app.serials_id_seq OWNED BY app.serials.id;

SELECT pg_catalog.setval('app.account_id_seq', 2, true);

SELECT pg_catalog.setval('app.numbers', 10, true);

SELECT pg_catalog.setval('app.serials_id_seq', 5, true);

CREATE FUNCTION app.total() RETURNS bigint
 LANGUAGE sql
AS $function$ SELECT count(*) FROM app.account $function$;
ALTER ROUTINE app.total() OWNER TO schema_dump_owner;

CREATE VIEW app.account_names AS
 SELECT id,
    owner_name
   FROM app.account;
ALTER VIEW app.account_names OWNER TO schema_dump_owner;

CREATE POLICY everyone ON app.account AS PERMISSIVE FOR ALL TO PUBLIC USING (true);

CREATE POLICY own_rows ON app.account AS PERMISSIVE FOR SELECT TO schema_dump_reader USING ((owner_name = CURRENT_USER));

CREATE POLICY writer_rows ON app.account AS RESTRICTIVE FOR INSERT TO schema_dump_writer WITH CHECK ((amount IS NOT NULL));

GRANT USAGE ON SCHEMA app TO schema_dump_reader;
GRANT USAGE ON SCHEMA app TO schema_dump_writer;

GRANT USAGE ON SEQUENCE app.account_id_seq TO schema_dump_writer;

REVOKE TRUNCATE ON TABLE app.account FROM schema_dump_owner;
GRANT SELECT ON TABLE app.account TO schema_dump_reader;
GRANT INSERT, UPDATE (owner_name) ON TABLE app.account TO schema_dump_writer;
GRANT SELECT (id), SELECT (owner_name) ON TABLE app.account TO schema_dump_writer WITH GRANT OPTION;

GRANT SELECT ON TABLE app.account_names TO schema_dump_reader WITH GRANT OPTION;
GRANT SELECT ON TABLE app.account_names TO schema_dump_writer;
SET ROLE schema_dump_reader;
GRANT SELECT ON TABLE app.account_names TO schema_dump_writer WITH GRANT OPTION;
RESET ROLE;
SET ROLE schema_dump_writer;
GRANT SELECT ON TABLE app.account_names TO PUBLIC;
RESET ROLE;

GRANT USAGE ON SEQUENCE app.numbers TO schema_dump_writer;

REVOKE USAGE ON TYPE app.state FROM PUBLIC;
GRANT USAGE ON TYPE app.state TO schema_dump_reader;

REVOKE EXECUTE ON ROUTINE app.total() FROM PUBLIC;
GRANT EXECUTE ON ROUTINE app.total() TO schema_dump_auditor WITH GRANT OPTION;
GRANT EXECUTE ON ROUTINE app.total() TO schema_dump_reader;
GRANT USAGE ON SCHEMA app TO schema_dump_auditor;
SET ROLE schema_dump_auditor;
GRANT EXECUTE ON ROUTINE app.total() TO schema_dump_writer;
RESET ROLE;
REVOKE USAGE ON SCHEMA app FROM schema_dump_auditor;

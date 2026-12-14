-- Owners, privileges, row-level security and sequence values, which the default options leave out.
-- schemas: app
CREATE ROLE schema_dump_owner;
CREATE ROLE schema_dump_reader;
CREATE ROLE schema_dump_writer;
CREATE ROLE schema_dump_auditor;

CREATE SCHEMA app AUTHORIZATION schema_dump_owner;
GRANT USAGE ON SCHEMA app TO schema_dump_reader, schema_dump_writer;

CREATE TYPE app.state AS ENUM ('a', 'b');
ALTER TYPE app.state OWNER TO schema_dump_owner;
REVOKE USAGE ON TYPE app.state FROM PUBLIC;
GRANT USAGE ON TYPE app.state TO schema_dump_reader;

CREATE DOMAIN app.amount AS int CHECK (VALUE >= 0);
ALTER DOMAIN app.amount OWNER TO schema_dump_owner;

CREATE SEQUENCE app.numbers;
ALTER SEQUENCE app.numbers OWNER TO schema_dump_owner;
GRANT USAGE ON SEQUENCE app.numbers TO schema_dump_writer;
SELECT setval('app.numbers', 10);

CREATE TABLE app.account (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  owner_name text NOT NULL,
  secret text,
  state app.state,
  amount app.amount
);
ALTER TABLE app.account OWNER TO schema_dump_owner;
GRANT SELECT ON app.account TO schema_dump_reader;
GRANT INSERT, UPDATE (owner_name) ON app.account TO schema_dump_writer;
GRANT SELECT (id, owner_name) ON app.account TO schema_dump_writer WITH GRANT OPTION;
REVOKE TRUNCATE ON app.account FROM schema_dump_owner;
ALTER TABLE app.account ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.account FORCE ROW LEVEL SECURITY;
CREATE POLICY own_rows ON app.account FOR SELECT TO schema_dump_reader USING (owner_name = current_user);
CREATE POLICY writer_rows ON app.account AS RESTRICTIVE FOR INSERT TO schema_dump_writer WITH CHECK (amount IS NOT NULL);
CREATE POLICY everyone ON app.account USING (true);
INSERT INTO app.account (owner_name) VALUES ('first'), ('second');

CREATE TABLE app.serials (
  id serial PRIMARY KEY
);
ALTER TABLE app.serials OWNER TO schema_dump_owner;
SELECT setval('app.serials_id_seq', 5);

GRANT USAGE ON SEQUENCE app.account_id_seq TO schema_dump_writer;

CREATE VIEW app.account_names AS SELECT id, owner_name FROM app.account;
ALTER VIEW app.account_names OWNER TO schema_dump_owner;
-- A chain of grant options: the owner to the reader, the reader to the writer, the writer to PUBLIC; and the owner grants the writer the same privilege.
GRANT SELECT ON app.account_names TO schema_dump_reader WITH GRANT OPTION;
GRANT SELECT ON app.account_names TO schema_dump_writer;
SET ROLE schema_dump_reader;
GRANT SELECT ON app.account_names TO schema_dump_writer WITH GRANT OPTION;
RESET ROLE;
SET ROLE schema_dump_writer;
GRANT SELECT ON app.account_names TO PUBLIC;
RESET ROLE;

CREATE FUNCTION app.total() RETURNS bigint LANGUAGE sql AS $$ SELECT count(*) FROM app.account $$;
ALTER FUNCTION app.total() OWNER TO schema_dump_owner;
REVOKE EXECUTE ON FUNCTION app.total() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION app.total() TO schema_dump_reader;
-- A role that grants through a grant option and then loses USAGE on the schema, which PostgreSQL lets its grant keep.
GRANT USAGE ON SCHEMA app TO schema_dump_auditor;
GRANT EXECUTE ON FUNCTION app.total() TO schema_dump_auditor WITH GRANT OPTION;
SET ROLE schema_dump_auditor;
GRANT EXECUTE ON FUNCTION app.total() TO schema_dump_writer;
RESET ROLE;
REVOKE USAGE ON SCHEMA app FROM schema_dump_auditor;

-- The schema public exists in every new database with its initial privileges, which differ from the default ones.
REVOKE ALL ON SCHEMA public FROM PUBLIC;

-- Partitioned tables whose checks and indexes call functions of another schema, two levels deep, among them a unique expression index.
-- schemas: app, other
CREATE SCHEMA app;
CREATE SCHEMA other;

CREATE FUNCTION other.ok(int) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$ SELECT $1 > 0 $$;
CREATE FUNCTION other.key(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT lower($1) $$;

CREATE TABLE app.ev (
  id int NOT NULL,
  k int NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(id))
) PARTITION BY LIST (k);

CREATE TABLE app.ev_1 PARTITION OF app.ev FOR VALUES IN (1) PARTITION BY LIST (id);
CREATE TABLE app.ev_1_1 PARTITION OF app.ev_1 FOR VALUES IN (1);
CREATE TABLE app.aa_2 PARTITION OF app.ev FOR VALUES IN (2);

CREATE INDEX ev_key_idx ON app.ev (other.key(v));
CREATE UNIQUE INDEX ev_uq ON app.ev (k, id, other.key(v));

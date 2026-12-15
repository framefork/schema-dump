-- A two-level partitioned table whose check and indexes call functions of its row type, built from its columns, as a whole-row reference is refused once
-- it has partitions; a partition's own check and index over such a function, and a partition attached later with another column order.
-- schemas: app, other
CREATE SCHEMA app;
CREATE SCHEMA other;

CREATE TABLE app.ev (
  id int NOT NULL,
  k int NOT NULL,
  v text
) PARTITION BY LIST (k);

CREATE FUNCTION other.ok(app.ev) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$ SELECT $1.id > 0 $$;
CREATE FUNCTION other.key(app.ev) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT lower($1.v) $$;

ALTER TABLE app.ev ADD CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev));
CREATE INDEX ev_key_idx ON app.ev (other.key(ROW(id, k, v)::app.ev));
CREATE UNIQUE INDEX ev_uq ON app.ev (k, id, other.key(ROW(id, k, v)::app.ev));

CREATE TABLE app.ev_1 PARTITION OF app.ev FOR VALUES IN (1) PARTITION BY LIST (id);
CREATE TABLE app.ev_1_1 PARTITION OF app.ev_1 FOR VALUES IN (1);
CREATE TABLE app.aa_2 PARTITION OF app.ev FOR VALUES IN (2);

ALTER TABLE app.aa_2 ADD CONSTRAINT aa_own CHECK (other.ok(ROW(id, k, v)::app.ev) AND id < 100);
CREATE INDEX aa_own_idx ON app.aa_2 (other.key(ROW(id, k, v)::app.ev), v);

CREATE TABLE app.zz_3 (
  v text,
  k int NOT NULL,
  id int NOT NULL,
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
);
ALTER TABLE app.ev ATTACH PARTITION app.zz_3 FOR VALUES IN (3);

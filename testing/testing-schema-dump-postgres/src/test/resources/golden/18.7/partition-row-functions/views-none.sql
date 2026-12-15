CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS other;

CREATE TABLE app.aa_2 (
  id integer NOT NULL,
  k integer NOT NULL,
  v text,
  CONSTRAINT aa_own CHECK ((other.ok(ROW(id, k, v)::app.ev) AND (id < 100))),
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
);
CREATE UNIQUE INDEX aa_2_k_id_key_idx ON app.aa_2 USING btree (k, id, other.key(ROW(id, k, v)::app.ev));
CREATE INDEX aa_2_key_idx ON app.aa_2 USING btree (other.key(ROW(id, k, v)::app.ev));
CREATE INDEX aa_own_idx ON app.aa_2 USING btree (other.key(ROW(id, k, v)::app.ev), v);
ALTER TABLE ONLY app.ev ATTACH PARTITION app.aa_2 FOR VALUES IN (2);

CREATE TABLE app.ev (
  id integer NOT NULL,
  k integer NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
) PARTITION BY LIST (k);
CREATE INDEX ev_key_idx ON ONLY app.ev USING btree (other.key(ROW(id, k, v)::app.ev));
CREATE UNIQUE INDEX ev_uq ON ONLY app.ev USING btree (k, id, other.key(ROW(id, k, v)::app.ev));

CREATE TABLE app.ev_1 (
  id integer NOT NULL,
  k integer NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
) PARTITION BY LIST (id);
CREATE UNIQUE INDEX ev_1_k_id_key_idx ON ONLY app.ev_1 USING btree (k, id, other.key(ROW(id, k, v)::app.ev));
CREATE INDEX ev_1_key_idx ON ONLY app.ev_1 USING btree (other.key(ROW(id, k, v)::app.ev));
ALTER TABLE ONLY app.ev ATTACH PARTITION app.ev_1 FOR VALUES IN (1);

CREATE TABLE app.ev_1_1 (
  id integer NOT NULL,
  k integer NOT NULL,
  v text,
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
);
CREATE UNIQUE INDEX ev_1_1_k_id_key_idx ON app.ev_1_1 USING btree (k, id, other.key(ROW(id, k, v)::app.ev));
CREATE INDEX ev_1_1_key_idx ON app.ev_1_1 USING btree (other.key(ROW(id, k, v)::app.ev));
ALTER TABLE ONLY app.ev_1 ATTACH PARTITION app.ev_1_1 FOR VALUES IN (1);

CREATE TABLE app.zz_3 (
  v text,
  k integer NOT NULL,
  id integer NOT NULL,
  CONSTRAINT ev_ok CHECK (other.ok(ROW(id, k, v)::app.ev))
);
CREATE UNIQUE INDEX zz_3_k_id_key_idx ON app.zz_3 USING btree (k, id, other.key(ROW(id, k, v)::app.ev));
CREATE INDEX zz_3_key_idx ON app.zz_3 USING btree (other.key(ROW(id, k, v)::app.ev));
ALTER TABLE ONLY app.ev ATTACH PARTITION app.zz_3 FOR VALUES IN (3);

CREATE FUNCTION other.key(app.ev) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION other.ok(app.ev) RETURNS boolean LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

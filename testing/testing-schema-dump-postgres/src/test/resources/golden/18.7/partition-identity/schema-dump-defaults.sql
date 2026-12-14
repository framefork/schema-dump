SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.part_ident (
  id integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME app.part_ident_id_seq START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 2147483647 CACHE 1 NO CYCLE) NOT NULL,
  k integer NOT NULL
) PARTITION BY LIST (k);

CREATE TABLE app.part_ident_1 (
  id integer CONSTRAINT part_ident_id_not_null NOT NULL,
  k integer CONSTRAINT part_ident_k_not_null NOT NULL
);
ALTER TABLE ONLY app.part_ident ATTACH PARTITION app.part_ident_1 FOR VALUES IN (1);

CREATE TABLE app.part_ident_2 (
  id integer CONSTRAINT part_ident_id_not_null NOT NULL,
  k integer CONSTRAINT part_ident_k_not_null NOT NULL
);
ALTER TABLE ONLY app.part_ident ATTACH PARTITION app.part_ident_2 FOR VALUES IN (2);

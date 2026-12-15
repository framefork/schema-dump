CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.part_ident (
  id integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  k integer NOT NULL
) PARTITION BY LIST (k);

CREATE TABLE app.part_ident_1 (
  id integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  k integer NOT NULL
);
ALTER TABLE ONLY app.part_ident ATTACH PARTITION app.part_ident_1 FOR VALUES IN (1);

CREATE TABLE app.part_ident_2 (
  id integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  k integer NOT NULL
);
ALTER TABLE ONLY app.part_ident ATTACH PARTITION app.part_ident_2 FOR VALUES IN (2);

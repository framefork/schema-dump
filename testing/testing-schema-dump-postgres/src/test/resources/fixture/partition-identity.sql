-- A partitioned table with an identity column, whose partitions get the identity from it.
CREATE SCHEMA app;

CREATE TABLE app.part_ident (
  id int GENERATED ALWAYS AS IDENTITY,
  k int NOT NULL
) PARTITION BY LIST (k);

CREATE TABLE app.part_ident_1 PARTITION OF app.part_ident FOR VALUES IN (1);
CREATE TABLE app.part_ident_2 PARTITION OF app.part_ident FOR VALUES IN (2);

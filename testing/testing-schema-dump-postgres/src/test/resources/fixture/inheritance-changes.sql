-- Inheritance children that change what they inherit: a NOT NULL and a default on an inherited column, a grandchild of such a child, and a column of its
-- own merged with a parent's column whose default it does not have.
CREATE SCHEMA app;

CREATE TABLE app.zz_p1 (
  a int NOT NULL,
  b text DEFAULT 'x'
);

CREATE TABLE app.zz_p2 (
  a int,
  c int DEFAULT 7,
  PRIMARY KEY (a)
);

CREATE TABLE app.aa_child (
  d int,
  a int DEFAULT 3
) INHERITS (app.zz_p1, app.zz_p2);
ALTER TABLE app.aa_child ALTER COLUMN c SET NOT NULL;
ALTER TABLE app.aa_child ALTER COLUMN c SET DEFAULT 9;

CREATE TABLE app.a_grand (
  e int
) INHERITS (app.aa_child);

CREATE TABLE app.late (
  a int NOT NULL,
  b text,
  z int
);
ALTER TABLE app.late INHERIT app.zz_p1;

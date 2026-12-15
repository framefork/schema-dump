-- An index and a check that call a function of the row type of their own table.
CREATE SCHEMA app;

CREATE TABLE app.person (
  id int PRIMARY KEY,
  first text,
  last text
);

CREATE FUNCTION app.full_name(app.person) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT $1.first || ' ' || $1.last $$;

CREATE INDEX person_full_name ON app.person (app.full_name(person));

CREATE TABLE app.checked (
  id int PRIMARY KEY,
  amount int
);

CREATE FUNCTION app.ok(app.checked) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$ SELECT $1.amount >= 0 $$;

ALTER TABLE app.checked ADD CONSTRAINT checked_ok CHECK (app.ok(checked));

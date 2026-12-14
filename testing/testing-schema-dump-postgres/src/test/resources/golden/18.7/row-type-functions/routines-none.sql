CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.checked (
  id integer NOT NULL,
  amount integer,
  CONSTRAINT checked_pkey PRIMARY KEY (id),
  CONSTRAINT checked_ok CHECK (app.ok(checked.*))
);

CREATE TABLE app.person (
  id integer NOT NULL,
  first text,
  last text,
  CONSTRAINT person_pkey PRIMARY KEY (id)
);
CREATE INDEX person_full_name ON app.person USING btree (app.full_name(person.*));

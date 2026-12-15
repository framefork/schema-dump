-- Materialized views with indexes that call functions: one that reads another materialized view, and one that takes the rows of its own view.
CREATE SCHEMA app;

CREATE TABLE app.person (
  id int PRIMARY KEY,
  first text
);

CREATE MATERIALIZED VIEW app.zmat AS SELECT count(*) AS n FROM app.person;

CREATE FUNCTION app.norm(text) RETURNS text LANGUAGE sql IMMUTABLE BEGIN ATOMIC SELECT $1 || (SELECT n FROM app.zmat)::text; END;

CREATE MATERIALIZED VIEW app.mat AS SELECT id, first FROM app.person;

CREATE INDEX mat_norm_idx ON app.mat (app.norm(first));

CREATE FUNCTION app.mat_key(app.mat) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT $1.first $$;

CREATE INDEX mat_key_idx ON app.mat (app.mat_key(mat));

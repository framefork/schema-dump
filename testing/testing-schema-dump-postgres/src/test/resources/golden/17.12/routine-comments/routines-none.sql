CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app.numbers AS ENUM ('a');
COMMENT ON TYPE app.numbers IS 'of the enum';

CREATE TYPE app.pair AS (
  a integer
);
COMMENT ON TYPE app.pair IS 'of the type, not the function';

CREATE SEQUENCE app.numbers AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;
COMMENT ON SEQUENCE app.numbers IS 'of the sequence';

CREATE SEQUENCE app.touch AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE TABLE app.no_comment (
  id integer
);

CREATE TABLE app.same_name (
  id integer
);
COMMENT ON TABLE app.same_name IS 'of the table';

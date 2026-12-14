SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE SEQUENCE app.numbers AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;
COMMENT ON SEQUENCE app.numbers IS 'of the sequence';

CREATE SEQUENCE app.touch AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE TYPE app.numbers AS ENUM ('a');
COMMENT ON TYPE app.numbers IS 'of the enum';

CREATE TYPE app.pair AS (
  a integer
);
COMMENT ON TYPE app.pair IS 'of the type, not the function';

CREATE TYPE app.span AS RANGE (SUBTYPE = double precision, MULTIRANGE_TYPE_NAME = app.span_multirange);
COMMENT ON TYPE app.span IS 'the range type';

CREATE TABLE app.no_comment (
  id integer
);

CREATE TABLE app.same_name (
  id integer
);
COMMENT ON TABLE app.same_name IS 'of the table';

CREATE FUNCTION app.no_comment() RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.no_comment() IS 'of the other function';

CREATE FUNCTION app.over(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.over(integer) IS 'the first one';

CREATE FUNCTION app.over(VARIADIC a text[]) RETURNS text
 LANGUAGE sql
AS $function$SELECT 'a'$function$;
COMMENT ON FUNCTION app.over(text[]) IS 'the second one';

CREATE FUNCTION app.over_text(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.over_text(integer) IS '～';

CREATE FUNCTION app.over_text(a text) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.over_text(text) IS '😀';

CREATE FUNCTION app.pair() RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.pair() IS 'of the function, not the type';

CREATE FUNCTION app.plain(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.plain(integer) IS 'it''s a
comment; -- x';

CREATE AGGREGATE app.row_count(*) (SFUNC = pg_catalog.int8inc, STYPE = bigint, INITCOND = '0');
COMMENT ON AGGREGATE app.row_count(*) IS 'the count';

CREATE FUNCTION app.rows(a integer) RETURNS TABLE(x integer)
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.rows(integer) IS 'the rows';

CREATE FUNCTION app.same_name() RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.same_name() IS 'of the function';

CREATE AGGREGATE app.total(integer) (SFUNC = pg_catalog.int4pl, STYPE = integer);
COMMENT ON AGGREGATE app.total(integer) IS 'the aggregate';

CREATE FUNCTION app.touch() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NEW; END$function$;
COMMENT ON FUNCTION app.touch() IS 'of the trigger function';

CREATE PROCEDURE app.run(a integer, INOUT b text, OUT c integer)
 LANGUAGE plpgsql
AS $procedure$BEGIN END$procedure$;
COMMENT ON PROCEDURE app.run(integer, text) IS 'the procedure';

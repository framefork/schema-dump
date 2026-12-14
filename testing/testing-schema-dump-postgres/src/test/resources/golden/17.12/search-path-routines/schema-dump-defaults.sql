SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS public;
COMMENT ON SCHEMA public IS 'standard public schema';

CREATE SEQUENCE public.thing_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TYPE public.mood AS ENUM ('a');

CREATE TYPE public.pair AS (
  a integer,
  m public.mood
);

CREATE TABLE public.thing (
  id integer NOT NULL DEFAULT nextval('thing_id_seq'::regclass),
  m public.mood,
  CONSTRAINT thing_pkey PRIMARY KEY (id)
);

ALTER SEQUENCE public.thing_id_seq OWNED BY public.thing.id;

CREATE FUNCTION app.body(a public.mood, b public.pair, e public.thing) RETURNS public.mood
 LANGUAGE plpgsql
AS $function$BEGIN RETURN a; END$function$;

CREATE FUNCTION app.tab(a public.mood) RETURNS TABLE(m public.mood)
 LANGUAGE sql
AS $function$SELECT a$function$;

CREATE FUNCTION app.things() RETURNS SETOF public.thing
 LANGUAGE sql
 SECURITY DEFINER ROWS 7
AS $function$SELECT * FROM thing$function$;

CREATE FUNCTION public.atomic(a integer, m public.mood DEFAULT 'a'::mood) RETURNS integer
 LANGUAGE sql
/*$body$*/
BEGIN ATOMIC
 SELECT 1;
 SELECT
         CASE
             WHEN (a > 1) THEN 2
             ELSE 3
         END AS "case";
END
/*$body$*/;

CREATE FUNCTION public.over_rows(b public.mood) RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION public.over_rows(a public.pair) RETURNS SETOF text
 LANGUAGE sql
AS $function$SELECT 1::text$function$;

CREATE FUNCTION public.quote("we""ird" integer DEFAULT 1, b text DEFAULT 'x;''y'::text) RETURNS text
 LANGUAGE sql
AS $function$ SELECT 'q'; $function$;

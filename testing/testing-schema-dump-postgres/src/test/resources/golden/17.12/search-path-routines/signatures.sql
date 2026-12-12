CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS public;
COMMENT ON SCHEMA public IS 'standard public schema';

CREATE TYPE public.mood AS ENUM ('a');

CREATE TYPE public.pair AS (
  a integer,
  m public.mood
);

CREATE SEQUENCE public.thing_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE public.thing (
  id integer NOT NULL DEFAULT nextval('thing_id_seq'::regclass),
  m public.mood,
  CONSTRAINT thing_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.body(a public.mood, b public.pair, e public.thing) RETURNS public.mood LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.tab(a public.mood) RETURNS TABLE(m public.mood) LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION app.things() RETURNS SETOF public.thing LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION public.atomic(a integer, m public.mood DEFAULT 'a'::mood) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 1
CREATE FUNCTION public.over_rows(b public.mood) RETURNS SETOF integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @overload 2
-- @table
CREATE FUNCTION public.over_rows(a public.pair) RETURNS SETOF text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

CREATE FUNCTION public.quote("we""ird" integer DEFAULT 1, b text DEFAULT 'x;''y'::text) RETURNS text LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

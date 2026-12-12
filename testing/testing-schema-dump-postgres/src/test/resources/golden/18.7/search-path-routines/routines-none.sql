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

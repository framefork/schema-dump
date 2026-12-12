CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE SCHEMA IF NOT EXISTS public;
COMMENT ON SCHEMA public IS 'standard public schema';

CREATE TYPE public.place AS (
  state public.state,
  coded public.coded
);

CREATE TYPE public.state AS ENUM ('new', 'paid');

CREATE DOMAIN public.coded AS integer
  CONSTRAINT coded_check CHECK ((next_code(VALUE) > 0))
  DEFAULT next_code(2);

CREATE SEQUENCE public."Order_Id_seq" AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE SEQUENCE public.counter AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE public.customer_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app_reporting.customer (
  id integer NOT NULL,
  main_id integer,
  other_id integer,
  CONSTRAINT customer_pkey PRIMARY KEY (id),
  CONSTRAINT customer_main_id_fkey FOREIGN KEY (main_id) REFERENCES public.customer(id),
  CONSTRAINT customer_other_id_fkey FOREIGN KEY (other_id) REFERENCES app_reporting.customer(id)
);

CREATE TABLE public."Order" (
  "Id" integer NOT NULL DEFAULT nextval('"Order_Id_seq"'::regclass),
  customer_id integer,
  CONSTRAINT "Order_pkey" PRIMARY KEY ("Id"),
  CONSTRAINT "Order_customer_id_fkey" FOREIGN KEY (customer_id) REFERENCES public.customer(id) ON DELETE CASCADE
);

CREATE TABLE public.child (
  id integer NOT NULL DEFAULT nextval('customer_id_seq'::regclass),
  state public.state DEFAULT 'new'::state,
  states public.state[],
  coded public.coded,
  place public.place,
  code integer DEFAULT next_code(1),
  next integer GENERATED ALWAYS AS (next_code(code)) STORED,
  extra integer,
  CONSTRAINT customer_code CHECK ((next_code(code) > 0))
) INHERITS (public.customer);

CREATE TABLE public.counted (
  id integer DEFAULT nextval('counter'::regclass)
);

CREATE TABLE public.customer (
  id integer NOT NULL DEFAULT nextval('customer_id_seq'::regclass),
  state public.state DEFAULT 'new'::state,
  states public.state[],
  coded public.coded,
  place public.place,
  code integer DEFAULT next_code(1),
  next integer GENERATED ALWAYS AS (next_code(code)) STORED,
  CONSTRAINT customer_pkey PRIMARY KEY (id),
  CONSTRAINT customer_code CHECK ((next_code(code) > 0))
);
CREATE INDEX customer_expression ON public.customer USING btree (next_code(code));
CREATE INDEX customer_next ON public.customer USING btree (next DESC);
COMMENT ON TABLE public.customer IS 'a customer';

CREATE TABLE public.event (
  day date NOT NULL,
  customer_id integer,
  CONSTRAINT event_pkey PRIMARY KEY (day),
  CONSTRAINT event_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customer(id)
) PARTITION BY RANGE (day);

-- @constraint event_note_day_fkey_1 FOREIGN KEY (day) REFERENCES public.event_rest(day)
CREATE TABLE public.event_note (
  day date,
  CONSTRAINT event_note_day_fkey FOREIGN KEY (day) REFERENCES public.event(day)
);

CREATE TABLE public.event_rest (
  day date NOT NULL,
  customer_id integer,
  CONSTRAINT event_rest_pkey PRIMARY KEY (day),
  CONSTRAINT event_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customer(id)
);
ALTER TABLE ONLY public.event ATTACH PARTITION public.event_rest DEFAULT;

CREATE TABLE public.order_line (
  order_id integer,
  CONSTRAINT order_line_order_id_fkey FOREIGN KEY (order_id) REFERENCES public."Order"("Id")
);

CREATE FUNCTION public.next_code(integer) RETURNS integer LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'body not dumped'; END$$;

-- @column id integer
-- @column state public.state
-- @column states public.state[]
-- @column coded public.coded
-- @column place public.place
-- @column code integer
-- @column next integer
-- @column following integer
CREATE VIEW app_reporting.customer_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::public.state AS state,
  NULL::public.state[] AS states,
  NULL::public.coded AS coded,
  NULL::public.place AS place,
  NULL::integer AS code,
  NULL::integer AS next,
  NULL::integer AS following
WHERE false;

-- @column id integer
-- @column state public.state
-- @column states public.state[]
-- @column coded public.coded
-- @column place public.place
-- @column code integer
-- @column next integer
-- @column following integer
CREATE VIEW public.customer_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::public.state AS state,
  NULL::public.state[] AS states,
  NULL::public.coded AS coded,
  NULL::public.place AS place,
  NULL::integer AS code,
  NULL::integer AS next,
  NULL::integer AS following
WHERE false;

-- @column id integer
-- @column state public.state
-- @column states public.state[]
-- @column coded public.coded
-- @column place public.place
-- @column code integer
-- @column next integer
-- @column following integer
CREATE MATERIALIZED VIEW public.stored_customer AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::public.state AS state,
  NULL::public.state[] AS states,
  NULL::public.coded AS coded,
  NULL::public.place AS place,
  NULL::integer AS code,
  NULL::integer AS next,
  NULL::integer AS following
WHERE false;
CREATE INDEX stored_customer_code ON public.stored_customer USING btree (code);

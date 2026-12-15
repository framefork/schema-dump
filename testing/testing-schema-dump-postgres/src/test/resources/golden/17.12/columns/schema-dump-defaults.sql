SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE FOREIGN DATA WRAPPER dummy;

CREATE SERVER "Dummy Server" FOREIGN DATA WRAPPER dummy;

CREATE TABLE app.arrays (
  a integer[],
  b integer[][][],
  c text[],
  d character varying(5)[],
  e character(3)[],
  f bpchar[],
  g "char"[],
  h name[],
  i bit(4)[],
  j bit varying(9)[],
  k numeric[],
  l numeric(6,2)[],
  m numeric(7,-1)[],
  n date[],
  o time(1) without time zone[],
  p time with time zone[],
  q timestamp(2) without time zone[],
  r timestamp with time zone[][],
  s interval[],
  t interval year[],
  u uuid[],
  v jsonb[],
  w int4range[],
  x datemultirange[],
  y boolean[],
  z bytea[]
);

CREATE TABLE app.characters (
  a text,
  b character varying,
  c character varying(7),
  d character(1),
  e character(5),
  f bpchar,
  g "char",
  h name,
  i bit(1),
  j bit(3),
  k bit varying,
  l bit varying(8),
  m bytea
);

CREATE TABLE app.collated (
  a text COLLATE pg_catalog."C",
  b character varying(3) COLLATE pg_catalog."C" NOT NULL DEFAULT 'x'::character varying
);

CREATE TABLE app.date (
  id integer NOT NULL,
  date date,
  CONSTRAINT date_pkey PRIMARY KEY (id)
);

CREATE TABLE app.defaults (
  a integer DEFAULT 1,
  b text DEFAULT 'it''s "q" \n'::text,
  c timestamp with time zone DEFAULT now(),
  d uuid DEFAULT gen_random_uuid(),
  e jsonb DEFAULT '{"a": 1, "b": [1, 2]}'::jsonb,
  f boolean NOT NULL DEFAULT true,
  g numeric(5,2) DEFAULT 1.5,
  h text[] DEFAULT '{}'::text[],
  i date DEFAULT CURRENT_DATE,
  j integer DEFAULT (1 + 2),
  k text,
  l timestamp with time zone DEFAULT CURRENT_TIMESTAMP(3),
  m text DEFAULT 'several
lines; and -- more'::text,
  n text DEFAULT 'back\slash ''quote'''::text,
  o text DEFAULT CURRENT_USER,
  p bytea DEFAULT '\x00'::bytea,
  q text DEFAULT ' DEFAULT NOT NULL '::text,
  r text NOT NULL DEFAULT '),('::text,
  s text DEFAULT concat('a', ', ', 'b)'),
  t character(3) NOT NULL DEFAULT 'x'::bpchar,
  u text DEFAULT 'nextval(''x_seq''::regclass)'::text,
  v integer[] DEFAULT ARRAY[1, 2],
  w integer DEFAULT 
CASE
    WHEN (CURRENT_USER = 'x'::name) THEN 1
    ELSE 2
END
);

CREATE TABLE app.dropped_column (
  a integer,
  c integer,
  d integer NOT NULL DEFAULT 3
);

CREATE TABLE app.generated (
  a integer,
  b integer GENERATED ALWAYS AS ((a * 2)) STORED,
  c text GENERATED ALWAYS AS (
CASE
    WHEN (a > 0) THEN 'a, b)'::text
    ELSE ('x'::text || (a)::text)
END) STORED NOT NULL
);

CREATE TABLE app.int4 (
  id integer NOT NULL,
  CONSTRAINT int4_pkey PRIMARY KEY (id)
);

CREATE TABLE app."json" (
  id integer NOT NULL,
  CONSTRAINT json_pkey PRIMARY KEY (id)
);

CREATE TABLE app.name (
  id integer NOT NULL,
  uuids uuid[],
  CONSTRAINT name_pkey PRIMARY KEY (id)
);

CREATE TABLE app.numbers (
  a smallint,
  b integer,
  c bigint,
  d real,
  e double precision,
  f real,
  g numeric,
  h numeric(10,0),
  i numeric(18,0),
  j numeric(3,5),
  k numeric(5,-2),
  l numeric(12,4),
  m money,
  n oid,
  o boolean
);

CREATE TABLE app.others (
  a uuid,
  b xml,
  c json,
  d jsonb,
  e jsonpath,
  f inet,
  g cidr,
  h macaddr,
  i macaddr8,
  j point,
  k box,
  l path,
  m polygon,
  n line,
  o lseg,
  p circle,
  q tsvector,
  r tsquery,
  s int4range,
  t numrange,
  u tstzrange,
  v daterange,
  w int4multirange,
  x regclass,
  y xid8,
  z pg_lsn,
  aa regtype,
  ab txid_snapshot,
  ac int2vector,
  ad oidvector
);

CREATE TABLE app.times (
  a date,
  b time without time zone,
  c time(3) without time zone,
  d time with time zone,
  e time(2) with time zone,
  f timestamp without time zone,
  g timestamp(0) without time zone,
  h timestamp with time zone,
  i timestamp(6) with time zone,
  j interval,
  k interval(3),
  l interval year,
  m interval year to month,
  n interval month,
  o interval day,
  p interval hour,
  q interval day to second(3),
  r interval minute to second(2)
);

CREATE UNLOGGED TABLE app.unlogged (
  a integer
);

CREATE TABLE app.uuid (
  id uuid NOT NULL,
  "json" json,
  name name,
  CONSTRAINT uuid_pkey PRIMARY KEY (id)
);

CREATE TABLE app.without_columns ();

CREATE FOREIGN TABLE app_reporting.foreign_table (
  a integer NOT NULL,
  b text
) SERVER "Dummy Server";
COMMENT ON FOREIGN TABLE app_reporting.foreign_table IS 'a foreign table';
COMMENT ON COLUMN app_reporting.foreign_table.b IS 'a column of a foreign table';

CREATE FUNCTION app.touch() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NEW; END$function$;

CREATE VIEW app_reporting.arrays AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r,
    s,
    t,
    u,
    v,
    w,
    x,
    y,
    z
   FROM app.arrays;

CREATE VIEW app_reporting.characters AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m
   FROM app.characters;

CREATE VIEW app_reporting.defaults AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r,
    s,
    t,
    u,
    v,
    w
   FROM app.defaults;

CREATE VIEW app_reporting.generated AS
 SELECT a,
    b,
    c
   FROM app.generated;

CREATE VIEW app_reporting.numbers AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o
   FROM app.numbers;

CREATE VIEW app_reporting.others AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r,
    s,
    t,
    u,
    v,
    w,
    x,
    y,
    z,
    aa,
    ab,
    ac,
    ad
   FROM app.others;

CREATE VIEW app_reporting.times AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r
   FROM app.times;

CREATE MATERIALIZED VIEW app_reporting.stored_arrays AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r,
    s,
    t,
    u,
    v,
    w,
    x,
    y,
    z
   FROM app.arrays;

CREATE MATERIALIZED VIEW app_reporting.stored_characters AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m
   FROM app.characters;

CREATE MATERIALIZED VIEW app_reporting.stored_generated AS
 SELECT a,
    b,
    c
   FROM app.generated;

CREATE MATERIALIZED VIEW app_reporting.stored_numbers AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o
   FROM app.numbers;

CREATE MATERIALIZED VIEW app_reporting.stored_others AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r,
    s,
    t,
    u,
    v,
    w,
    x,
    y,
    z,
    aa,
    ab,
    ac,
    ad
   FROM app.others;

CREATE MATERIALIZED VIEW app_reporting.stored_times AS
 SELECT a,
    b,
    c,
    d,
    e,
    f,
    g,
    h,
    i,
    j,
    k,
    l,
    m,
    n,
    o,
    p,
    q,
    r
   FROM app.times;

CREATE TRIGGER touch BEFORE INSERT ON app.collated FOR EACH ROW EXECUTE FUNCTION app.touch();

CREATE RULE ignore AS
    ON INSERT TO app.unlogged DO INSTEAD NOTHING;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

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

-- @column a integer[]
-- @column b integer[]
-- @column c text[]
-- @column d character varying(5)[]
-- @column e character(3)[]
-- @column f bpchar[]
-- @column g "char"[]
-- @column h name[]
-- @column i bit(4)[]
-- @column j bit varying(9)[]
-- @column k numeric[]
-- @column l numeric(6,2)[]
-- @column m numeric(7,-1)[]
-- @column n date[]
-- @column o time(1) without time zone[]
-- @column p time with time zone[]
-- @column q timestamp(2) without time zone[]
-- @column r timestamp with time zone[]
-- @column s interval[]
-- @column t interval year[]
-- @column u uuid[]
-- @column v jsonb[]
-- @column w int4range[]
-- @column x datemultirange[]
-- @column y boolean[]
-- @column z bytea[]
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

-- @column a text
-- @column b character varying
-- @column c character varying(7)
-- @column d character(1)
-- @column e character(5)
-- @column f bpchar
-- @column g "char"
-- @column h name
-- @column i bit(1)
-- @column j bit(3)
-- @column k bit varying
-- @column l bit varying(8)
-- @column m bytea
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

-- @column a integer
-- @column b text
-- @column c timestamp with time zone
-- @column d uuid
-- @column e jsonb
-- @column f boolean
-- @column g numeric(5,2)
-- @column h text[]
-- @column i date
-- @column j integer
-- @column k text
-- @column l timestamp with time zone
-- @column m text
-- @column n text
-- @column o text
-- @column p bytea
-- @column q text
-- @column r text
-- @column s text
-- @column t character(3)
-- @column u text
-- @column v integer[]
-- @column w integer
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

-- @column a integer
-- @column b integer
-- @column c text
CREATE VIEW app_reporting.generated AS
 SELECT a,
    b,
    c
   FROM app.generated;

-- @column a smallint
-- @column b integer
-- @column c bigint
-- @column d real
-- @column e double precision
-- @column f real
-- @column g numeric
-- @column h numeric(10,0)
-- @column i numeric(18,0)
-- @column j numeric(3,5)
-- @column k numeric(5,-2)
-- @column l numeric(12,4)
-- @column m money
-- @column n oid
-- @column o boolean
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

-- @column a uuid
-- @column b xml
-- @column c json
-- @column d jsonb
-- @column e jsonpath
-- @column f inet
-- @column g cidr
-- @column h macaddr
-- @column i macaddr8
-- @column j point
-- @column k box
-- @column l path
-- @column m polygon
-- @column n line
-- @column o lseg
-- @column p circle
-- @column q tsvector
-- @column r tsquery
-- @column s int4range
-- @column t numrange
-- @column u tstzrange
-- @column v daterange
-- @column w int4multirange
-- @column x regclass
-- @column y xid8
-- @column z pg_lsn
-- @column aa regtype
-- @column ab txid_snapshot
-- @column ac int2vector
-- @column ad oidvector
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

-- @column a date
-- @column b time without time zone
-- @column c time(3) without time zone
-- @column d time with time zone
-- @column e time(2) with time zone
-- @column f timestamp without time zone
-- @column g timestamp(0) without time zone
-- @column h timestamp with time zone
-- @column i timestamp(6) with time zone
-- @column j interval
-- @column k interval(3)
-- @column l interval year
-- @column m interval year to month
-- @column n interval month
-- @column o interval day
-- @column p interval hour
-- @column q interval day to second(3)
-- @column r interval minute to second(2)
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

-- @column a integer[]
-- @column b integer[]
-- @column c text[]
-- @column d character varying(5)[]
-- @column e character(3)[]
-- @column f bpchar[]
-- @column g "char"[]
-- @column h name[]
-- @column i bit(4)[]
-- @column j bit varying(9)[]
-- @column k numeric[]
-- @column l numeric(6,2)[]
-- @column m numeric(7,-1)[]
-- @column n date[]
-- @column o time(1) without time zone[]
-- @column p time with time zone[]
-- @column q timestamp(2) without time zone[]
-- @column r timestamp with time zone[]
-- @column s interval[]
-- @column t interval year[]
-- @column u uuid[]
-- @column v jsonb[]
-- @column w int4range[]
-- @column x datemultirange[]
-- @column y boolean[]
-- @column z bytea[]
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

-- @column a text
-- @column b character varying
-- @column c character varying(7)
-- @column d character(1)
-- @column e character(5)
-- @column f bpchar
-- @column g "char"
-- @column h name
-- @column i bit(1)
-- @column j bit(3)
-- @column k bit varying
-- @column l bit varying(8)
-- @column m bytea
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

-- @column a integer
-- @column b integer
-- @column c text
CREATE MATERIALIZED VIEW app_reporting.stored_generated AS
 SELECT a,
    b,
    c
   FROM app.generated;

-- @column a smallint
-- @column b integer
-- @column c bigint
-- @column d real
-- @column e double precision
-- @column f real
-- @column g numeric
-- @column h numeric(10,0)
-- @column i numeric(18,0)
-- @column j numeric(3,5)
-- @column k numeric(5,-2)
-- @column l numeric(12,4)
-- @column m money
-- @column n oid
-- @column o boolean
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

-- @column a uuid
-- @column b xml
-- @column c json
-- @column d jsonb
-- @column e jsonpath
-- @column f inet
-- @column g cidr
-- @column h macaddr
-- @column i macaddr8
-- @column j point
-- @column k box
-- @column l path
-- @column m polygon
-- @column n line
-- @column o lseg
-- @column p circle
-- @column q tsvector
-- @column r tsquery
-- @column s int4range
-- @column t numrange
-- @column u tstzrange
-- @column v daterange
-- @column w int4multirange
-- @column x regclass
-- @column y xid8
-- @column z pg_lsn
-- @column aa regtype
-- @column ab txid_snapshot
-- @column ac int2vector
-- @column ad oidvector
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

-- @column a date
-- @column b time without time zone
-- @column c time(3) without time zone
-- @column d time with time zone
-- @column e time(2) with time zone
-- @column f timestamp without time zone
-- @column g timestamp(0) without time zone
-- @column h timestamp with time zone
-- @column i timestamp(6) with time zone
-- @column j interval
-- @column k interval(3)
-- @column l interval year
-- @column m interval year to month
-- @column n interval month
-- @column o interval day
-- @column p interval hour
-- @column q interval day to second(3)
-- @column r interval minute to second(2)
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

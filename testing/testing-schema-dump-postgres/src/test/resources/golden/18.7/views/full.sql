CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app._rows AS ENUM ('x');

-- @array-type app.rows _rows_1
CREATE TYPE app.of_rows AS (
  one app.rows,
  several app.rows[],
  domain app.over_rows
);

CREATE TYPE app.state AS ENUM ('new', 'paid');

CREATE DOMAIN app.code AS character varying(9) NOT NULL;

CREATE DOMAIN app.over_rows AS app.rows;

-- @not-generated
CREATE DOMAIN elsewhere.amount AS numeric(7,3) NOT NULL;

CREATE SEQUENCE app.defaults_id_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE TABLE app.customer (
  id integer NOT NULL,
  name character varying(20) NOT NULL DEFAULT 'x'::character varying,
  total numeric(8,2),
  at timestamp(3) with time zone,
  tags text[][],
  state app.state DEFAULT 'new'::app.state,
  code app.code,
  wait interval day to second(2),
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

-- @array-type app.rows _rows_1
CREATE TABLE app_reporting.of_rows (
  one app.rows,
  several app.rows[],
  domain app.over_rows,
  composite app.of_rows,
  plain app.plain
);

CREATE TABLE app_reporting.of_stored_rows (
  one app_reporting.stored_rows
);

-- @column "select" integer
-- @column "with space" character varying(20)
CREATE VIEW app."View; 'x' ""y""" AS
 SELECT id AS "select",
    name AS "with space"
   FROM app.customer;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.a_view_over_a_view AS
 SELECT id,
    name,
    total,
    at,
    tags,
    state,
    code,
    wait
   FROM app.plain;

-- @column alter integer
-- @column comment character varying(20)
CREATE VIEW app.aliases AS
 SELECT alter.id AS alter,
    comment.name AS comment
   FROM ((app.customer alter
     JOIN app.customer comment ON ((comment.id = alter.id)))
     JOIN app.customer view ON ((view.id = comment.id)));

-- @column state app.state
-- @column many bigint
-- @column total numeric
-- @column average numeric(8,3)
-- @column latest timestamp with time zone
-- @column names character varying[]
-- @column windowed bigint
CREATE VIEW app.computed AS
 SELECT state,
    count(*) AS many,
    sum(total) AS total,
    (avg(total))::numeric(8,3) AS average,
    max(at) AS latest,
    array_agg(name) AS names,
    count(*) OVER () AS windowed
   FROM app.customer
  GROUP BY state;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column state app.state
CREATE VIEW app.defaults AS
 SELECT id,
    name,
    total,
    state
   FROM app.customer;
ALTER VIEW app.defaults ALTER COLUMN id SET DEFAULT nextval('app.defaults_id_seq'::regclass);
ALTER VIEW app.defaults ALTER COLUMN name SET DEFAULT 
CASE
    WHEN (CURRENT_USER = 'x'::name) THEN 'a'::text
    ELSE 'it''s; b'::text
END;
ALTER VIEW app.defaults ALTER COLUMN state SET DEFAULT 'paid'::app.state;

-- @column a text
-- @column b text
-- @column c text
-- @column "AS" text
-- @column d text
-- @column e integer
-- @column f numeric
-- @column g integer[]
-- @column h jsonb
-- @column i integer
CREATE VIEW app.literals AS
 SELECT 'it''s; -- "x" $$ /* y */'::text AS a,
    'back\slash ''quote''
line'::text AS b,
    '/* body not dumped */'::text AS c,
    'AS
'::text AS "AS",
    NULL::text AS d,
    1 AS e,
    2.5 AS f,
    ARRAY[ARRAY[1]] AS g,
    ('{"a": [1, 2]}'::jsonb -> 'a'::text) AS h,
    x AS i
   FROM ( SELECT 1 AS x) "quoted'name";

-- @column deep integer
CREATE VIEW app.nested AS
 WITH a AS MATERIALIZED (
         SELECT customer.id
           FROM app.customer
        ), b AS (
         VALUES (1), (2)
        )
 SELECT
        CASE
            WHEN (id > 1) THEN
            CASE
                WHEN (id > 2) THEN
                CASE
                    WHEN (id > 3) THEN
                    CASE
                        WHEN (id > 4) THEN
                        CASE
                            WHEN (id > 5) THEN
                            CASE
                                WHEN (EXISTS ( SELECT 1
                                   FROM ( SELECT d.id
   FROM ( SELECT c.id
     FROM ( SELECT x.id
       FROM b x(id)
    UNION
     SELECT 3) c
  UNION ALL
   SELECT 4) d) e)) THEN 1
                                ELSE 2
                            END
                            ELSE NULL::integer
                        END
                        ELSE NULL::integer
                    END
                    ELSE NULL::integer
                END
                ELSE NULL::integer
            END
            ELSE NULL::integer
        END AS deep
   FROM a;

-- @column a double precision
-- @column b boolean
-- @column c double precision
-- @column d integer
-- @column e integer
-- @column f boolean
-- @column g text
-- @column h integer
-- @column i text
-- @column j boolean
-- @column k integer
CREATE VIEW app.operators AS
 SELECT (@-@ '[(0,0),(1,1)]'::lseg) AS a,
    ('(1,1),(0,0)'::box <<| '(3,3),(2,2)'::box) AS b,
    (|/ (25.0)::double precision) AS c,
    (- (- id)) AS d,
    (id - '-1'::integer) AS e,
    ((name)::text !~~* 'x'::text) AS f,
    ('{}'::jsonb #>> '{a}'::text[]) AS g,
    (1 / id) AS h,
    'CREATE VIEW
CREATE VIEW x AS
COMMENT ON y
=======
'::text AS i,
    (id <> (- id)) AS j,
    ((2 * '-3'::integer) * id) AS k
   FROM app.customer;

-- @column id integer
CREATE VIEW app.options AS
 SELECT id
   FROM app.customer
  WHERE (id > 1);

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.over_stored AS
 SELECT id,
    name,
    total,
    at,
    tags,
    state,
    code,
    wait
   FROM app.stored;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE VIEW app.plain AS
 SELECT id,
    name,
    total,
    at,
    tags,
    state,
    code,
    wait
   FROM app.customer;
COMMENT ON VIEW app.plain IS 'it''s; a view';
COMMENT ON COLUMN app.plain.name IS 'a column of a view';

-- @column n integer
-- @column large boolean
CREATE VIEW app.recursive AS
 WITH RECURSIVE r(n) AS (
         SELECT 1 AS "?column?"
        UNION ALL
         SELECT (r_1.n + 1)
           FROM r r_1
          WHERE (r_1.n < 5)
        )
 SELECT n,
    (n > 2) AS large
   FROM r;

-- @column a integer
-- @column "B c" character varying(20)
-- @column "quo""te" numeric(8,2)
-- @column "it's; -- x" app.state
CREATE VIEW app.renamed AS
 SELECT id AS a,
    name AS "B c",
    total AS "quo""te",
    state AS "it's; -- x"
   FROM app.customer;

-- @column id integer
-- @column name character varying(20)
CREATE VIEW app.rows AS
 SELECT id,
    name
   FROM app.customer;

-- @column id integer
CREATE VIEW app.united AS
( SELECT customer.id
   FROM app.customer
  ORDER BY customer.id
 LIMIT 1)
UNION ALL
 SELECT 2 AS id;

-- @column create_ integer
-- @column comment character varying
CREATE VIEW app.united_more AS
 SELECT customer.id AS create_,
    customer.name AS comment
   FROM app.customer
EXCEPT (
         SELECT 1 AS create_,
            'x'::text AS comment
        INTERSECT (
                 SELECT 2 AS create_,
                    'y'::text AS comment
                UNION
                 SELECT 3 AS create_,
                    'z'::text AS comment
        )
)
  ORDER BY 1;

-- @column x integer
-- @column y text
CREATE VIEW app.valued AS
 SELECT column1 AS x,
    column2 AS y
   FROM (VALUES (1,'a'::text), (2,'b'::text)) "*VALUES*";

-- @no-columns
CREATE VIEW app.without_columns AS
 SELECT
   FROM app.customer;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
-- @column amount elsewhere.amount
CREATE VIEW app_reporting.over_other_schema AS
 SELECT p.id,
    p.name,
    p.total,
    p.at,
    p.tags,
    p.state,
    p.code,
    p.wait,
    h.amount
   FROM (app.plain p
     JOIN elsewhere.hidden h USING (id));

-- @array-type app.rows _rows_1
-- @column one app.rows
-- @column several app.rows[]
-- @column domain app.over_rows
-- @column composite app.of_rows
-- @column plain app.plain
CREATE VIEW app_reporting.over_rows AS
 SELECT one,
    several,
    domain,
    composite,
    plain
   FROM app_reporting.of_rows;

-- @column other smallint
CREATE VIEW app_reporting.plain AS
 SELECT (1)::smallint AS other;

-- @column id integer
-- @column name character varying(20)
-- @column total numeric(8,2)
-- @column at timestamp(3) with time zone
-- @column tags text[]
-- @column state app.state
-- @column code app.code
-- @column wait interval day to second(2)
CREATE MATERIALIZED VIEW app.stored AS
 SELECT id,
    name,
    total,
    at,
    tags,
    state,
    code,
    wait
   FROM app.customer;
CREATE INDEX stored_expression ON app.stored USING btree (upper((name)::text));
CREATE UNIQUE INDEX stored_id ON app.stored USING btree (id);
CREATE INDEX stored_name ON app.stored USING btree (name DESC, id);
COMMENT ON MATERIALIZED VIEW app.stored IS 'a materialized view';
COMMENT ON COLUMN app.stored.state IS 'a column of a materialized view';

-- @array-type app.rows _rows_1
-- @column one app.rows
-- @column several app.rows[]
-- @column domain app.over_rows
-- @column composite app.of_rows
-- @column plain app.plain
CREATE MATERIALIZED VIEW app_reporting.stored_rows AS
 SELECT one,
    several,
    domain,
    composite,
    plain
   FROM app_reporting.of_rows;

-- @column id integer
-- @column at timestamp(3) with time zone
-- @column state app.state
CREATE MATERIALIZED VIEW app_reporting.stored_twice AS
 SELECT s.id,
    s.at,
    p.state
   FROM (app.stored s
     JOIN app.plain p USING (id));

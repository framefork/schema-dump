CREATE SCHEMA IF NOT EXISTS app;
COMMENT ON SCHEMA app IS 'it''s the schema; -- really';

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app."$dollar$" (
  "$1" integer,
  "a$b" integer
);

CREATE TABLE app."Mixed Table" (
  "Mixed Column" integer NOT NULL,
  "with space" text,
  "quo""te" integer,
  class integer,
  "ünïcode" integer,
  CONSTRAINT "Mixed Table_pkey" PRIMARY KEY ("Mixed Column")
);
COMMENT ON TABLE app."Mixed Table" IS E'mixed "comment" with \\ and */ and ž
and a second line;

-- @constraint and a third\r
and a carriage return';
COMMENT ON COLUMN app."Mixed Table"."Mixed Column" IS 'a column; with -- $$dollars$$ '' and "quotes"';
COMMENT ON COLUMN app."Mixed Table"."quo""te" IS 'C:\path';

CREATE TABLE app."UPPER" (
  id integer
);

CREATE TABLE app.hostile (
  id integer NOT NULL,
  "a;b" integer DEFAULT 3,
  "a""q" text DEFAULT 'x;y--z'::text,
  "c,d" text,
  "(" integer,
  "default" integer,
  "not" integer NOT NULL,
  "constraint" integer,
  generated integer,
  "collate" text,
  defaulted text DEFAULT 'x'::text,
  period integer,
  "time" time without time zone,
  "primary" integer,
  type text,
  "order" integer,
  "it's" integer,
  CONSTRAINT hostile_pkey PRIMARY KEY (id),
  CONSTRAINT "check ( me" UNIQUE (period, "c,d"),
  CONSTRAINT "references x(" UNIQUE ("order", "a""q"),
  CONSTRAINT hostile_order_fkey FOREIGN KEY ("order") REFERENCES app."Mixed Table"("Mixed Column"),
  CONSTRAINT "a;b" CHECK (("a;b" > 0))
);
CREATE INDEX "select" ON app.hostile USING btree ("a;b" DESC, "c,d");
COMMENT ON TABLE app.hostile IS 'has; semi -- dash ''quote'' "dq" \ back';
COMMENT ON COLUMN app.hostile."a;b" IS 'line1
line2; -- x';

CREATE TABLE app."schema.with.dots" (
  id integer
);

CREATE TABLE app."table" (
  a text,
  b text,
  c text,
  d integer,
  CONSTRAINT "to hostile" FOREIGN KEY (d, a) REFERENCES app.hostile(period, "c,d")
);

CREATE TABLE app.upper (
  id integer,
  x1 integer
);

-- @column "Mixed Column" integer
-- @column "with space" text
-- @column "quo""te" integer
-- @column class integer
-- @column "ünïcode" integer
CREATE VIEW app."Mixed View" AS
/* body not dumped */
SELECT
  NULL::integer AS "Mixed Column",
  NULL::text AS "with space",
  NULL::integer AS "quo""te",
  NULL::integer AS class,
  NULL::integer AS "ünïcode"
WHERE false;

-- @column id integer
-- @column "a;b" integer
-- @column "a""q" text
-- @column "c,d" text
-- @column "(" integer
-- @column "default" integer
-- @column "not" integer
-- @column "constraint" integer
-- @column generated integer
-- @column "collate" text
-- @column defaulted text
-- @column period integer
-- @column "time" time without time zone
-- @column "primary" integer
-- @column type text
-- @column "order" integer
-- @column "it's" integer
CREATE VIEW app.hostile_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::integer AS "a;b",
  NULL::text AS "a""q",
  NULL::text AS "c,d",
  NULL::integer AS "(",
  NULL::integer AS "default",
  NULL::integer AS "not",
  NULL::integer AS "constraint",
  NULL::integer AS generated,
  NULL::text AS "collate",
  NULL::text AS defaulted,
  NULL::integer AS period,
  NULL::time without time zone AS "time",
  NULL::integer AS "primary",
  NULL::text AS type,
  NULL::integer AS "order",
  NULL::integer AS "it's"
WHERE false;

-- @column id integer
-- @column "a;b" integer
-- @column "a""q" text
-- @column "c,d" text
-- @column "(" integer
-- @column "default" integer
-- @column "not" integer
-- @column "constraint" integer
-- @column generated integer
-- @column "collate" text
-- @column defaulted text
-- @column period integer
-- @column "time" time without time zone
-- @column "primary" integer
-- @column type text
-- @column "order" integer
-- @column "it's" integer
CREATE MATERIALIZED VIEW app."Mixed; Stored" AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::integer AS "a;b",
  NULL::text AS "a""q",
  NULL::text AS "c,d",
  NULL::integer AS "(",
  NULL::integer AS "default",
  NULL::integer AS "not",
  NULL::integer AS "constraint",
  NULL::integer AS generated,
  NULL::text AS "collate",
  NULL::text AS defaulted,
  NULL::integer AS period,
  NULL::time without time zone AS "time",
  NULL::integer AS "primary",
  NULL::text AS type,
  NULL::integer AS "order",
  NULL::integer AS "it's"
WHERE false;
CREATE INDEX "stored; index" ON app."Mixed; Stored" USING btree ("a;b", "it's");

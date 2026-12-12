CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app."Mixed Enum" AS ENUM ('x');

CREATE TYPE app."Mixed Type" AS (
  "A" app."Mixed Enum",
  "B c" app."Mixed Domain"[]
);

CREATE TYPE app._odd AS ENUM ('x');

CREATE TYPE app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be AS ENUM ('z');

CREATE TYPE app.address AS (
  street text,
  state app.state,
  amount app.amount
);
COMMENT ON TYPE app.address IS 'the address';
COMMENT ON COLUMN app.address.street IS 'the street';

CREATE TYPE app.counter AS ENUM ('one');
COMMENT ON TYPE app.counter IS 'the enum, on the sequence';

CREATE TYPE app.dropped_attribute AS (
  a integer,
  c date,
  d boolean
);

CREATE TYPE app.hostile_labels AS ENUM ('a;b', 'it''s', '--x', 'back\slash', '(', 'c,d', '', 'A b', 'a-B', '1x', 'ENUM', E'two\r
lines');

CREATE TYPE app.no_attributes AS ();

CREATE TYPE app.no_labels AS ENUM ();
COMMENT ON TYPE app.no_labels IS 'no class has this comment';

CREATE TYPE app.odd AS ENUM ('y');

CREATE TYPE app.state AS ENUM ('draft', 'new', 'paid');
COMMENT ON TYPE app.state IS 'it''s; the state';

CREATE TYPE app_reporting.place AS (
  address app.address,
  addresses app.address[],
  state app.state,
  states app.state[],
  amount app.amount,
  amounts app.amount[],
  own app_reporting.state,
  hidden elsewhere.state,
  hidden_number elsewhere.number,
  checked app.checked,
  over_checked app.over_checked,
  texts app.texts,
  texts_array app.texts[],
  day app.day,
  duration app.duration,
  whole app.whole,
  a interval minute to second(2),
  b time(2) without time zone,
  c timestamp(1) without time zone[],
  d numeric(7,-1),
  e character(4)[],
  f date,
  g character varying(9),
  h integer[][],
  i int2vector,
  j text COLLATE pg_catalog."C",
  k double precision,
  l uuid,
  "m;,(" integer
);

CREATE TYPE app_reporting.state AS ENUM ('other');

CREATE DOMAIN app."Mixed Domain" AS app."Mixed Enum";

CREATE DOMAIN app._odd_domain AS integer;

CREATE DOMAIN app.amount AS numeric(12,2)
  CONSTRAINT amount_check CHECK ((VALUE > (0)::numeric));
COMMENT ON DOMAIN app.amount IS 'the amount';

CREATE DOMAIN app.amounts AS app.amount[];

CREATE DOMAIN app.bits AS bit(5);

CREATE DOMAIN app.checked AS numeric(8,3) NOT NULL
  CONSTRAINT a CHECK ((VALUE > (1)::numeric))
  CONSTRAINT b CHECK ((VALUE < (9)::numeric))
  DEFAULT 5;

CREATE DOMAIN app.code AS character varying(20) COLLATE pg_catalog."C" NOT NULL
  DEFAULT 'q'::character varying;

CREATE DOMAIN app.day AS date;

CREATE DOMAIN app.duration AS interval hour to minute;

CREATE DOMAIN app.l AS integer[];

CREATE DOMAIN app.long_duration AS interval year to month;

CREATE DOMAIN app.moment AS timestamp(3) with time zone;

CREATE DOMAIN app.numbers AS numeric(6,2)[];

CREATE DOMAIN app.odd_domain AS integer;

-- @array-type app.odd _odd_1
CREATE DOMAIN app.odds AS app.odd[];

CREATE DOMAIN app.over_checked AS app.checked
  CONSTRAINT y CHECK (((VALUE)::numeric < (8)::numeric))
  CONSTRAINT z CHECK (((VALUE)::numeric > (2)::numeric))
  DEFAULT 5;

CREATE DOMAIN app.over_enum AS app.state
  DEFAULT 'new'::app.state;

CREATE DOMAIN app.over_enums AS app.state[];

CREATE DOMAIN app.over_over_checked AS app.over_checked
  CONSTRAINT w CHECK (((VALUE)::numeric <> (4)::numeric)) NOT VALID
  CONSTRAINT x CHECK (((VALUE)::numeric <> (3)::numeric))
  DEFAULT 4;

CREATE DOMAIN app.same_check AS integer
  CONSTRAINT same CHECK ((VALUE > 0));

CREATE DOMAIN app.short_texts AS character varying(4)[]
  CONSTRAINT short_texts_check CHECK ((array_length(VALUE, 1) < 3));

CREATE DOMAIN app.texts AS text[];

CREATE DOMAIN app.whole AS integer
  DEFAULT CASE WHEN (CURRENT_USER = 'x'::name) THEN 1 ELSE 2 END;

CREATE DOMAIN app_reporting.same_check AS integer
  CONSTRAINT same CHECK ((VALUE > 1));

-- @not-generated
CREATE DOMAIN elsewhere.number AS numeric(5,1) NOT NULL;

-- @not-generated
CREATE DOMAIN elsewhere.over_number AS elsewhere.number;

-- @not-generated
CREATE DOMAIN information_schema.cardinal_number AS integer
  CONSTRAINT cardinal_number_domain_check CHECK ((VALUE >= 0));

-- @not-generated
CREATE DOMAIN information_schema.sql_identifier AS name;

CREATE SEQUENCE app.counter AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE TABLE app._odd_table (
  id integer
);

CREATE TABLE app.customer (
  id integer NOT NULL,
  state app.state NOT NULL DEFAULT 'new'::app.state,
  amount app.amount,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

-- @array-type app.odd _odd_1
-- @array-type app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be _a_name_of_sixty_three_characters_which_is_as_long_as_one_can_b
-- @array-type app.odd_domain _odd_domain_1
-- @array-type app.odd_table _odd_table_1
CREATE TABLE app.odd_arrays (
  odd app.odd[],
  _odd app._odd[],
  long app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be[],
  odd_domain app.odd_domain[],
  odd_table app.odd_table[],
  odds app.odds
);

CREATE TABLE app.odd_table (
  id integer
);

CREATE TABLE app.parted (
  code app.code,
  amount app.amount
) PARTITION BY LIST (code);

CREATE TABLE app.parted_rest (
  code app.code,
  amount app.amount
);
ALTER TABLE ONLY app.parted ATTACH PARTITION app.parted_rest DEFAULT;

CREATE TABLE app.same (
  id integer,
  CONSTRAINT same CHECK ((id > 2))
);

CREATE TABLE app.states (
  here app.state,
  there app_reporting.state,
  hidden elsewhere.state
);

CREATE TABLE app.typed (
  street text NOT NULL,
  state app.state,
  amount app.amount,
  CONSTRAINT typed_pkey PRIMARY KEY (street)
);

CREATE TABLE app_reporting.summary (
  id integer NOT NULL,
  state app.state DEFAULT 'new'::app.state,
  own app_reporting.state,
  states app.state[] DEFAULT '{new,paid}'::app.state[],
  own_states app_reporting.state[],
  states_2 app.state[][],
  address app.address,
  addresses app.address[],
  place app_reporting.place,
  customer app.customer,
  customers app.customer[],
  amount app.amount,
  amounts app.amount[],
  amount_array app.amounts,
  code app.code,
  codes app.code[],
  code_2 app.code DEFAULT 'r'::character varying,
  checked app.checked,
  over_checked app.over_checked,
  over_over_checked app.over_over_checked NOT NULL,
  texts app.texts,
  texts_array app.texts[],
  short_texts app.short_texts,
  numbers app.numbers,
  l app.l,
  over_enum app.over_enum,
  over_enums app.over_enums,
  moment app.moment,
  moments app.moment[],
  day app.day,
  duration app.duration,
  long_duration app.long_duration,
  bits app.bits,
  whole app.whole,
  mixed app."Mixed Enum" DEFAULT 'x'::app."Mixed Enum",
  mixed_domain app."Mixed Domain",
  mixed_type app."Mixed Type",
  no_labels app.no_labels,
  no_attributes app.no_attributes,
  hostile app.hostile_labels DEFAULT 'a;b'::app.hostile_labels,
  hidden_state elsewhere.state,
  hidden_states elsewhere.state[],
  hidden_number elsewhere.number,
  hidden_numbers elsewhere.number[],
  hidden_over_number elsewhere.over_number,
  hidden_address elsewhere.address,
  hidden_place elsewhere.place,
  catalog_name information_schema.sql_identifier,
  catalog_number information_schema.cardinal_number,
  CONSTRAINT summary_pkey PRIMARY KEY (id)
);
CREATE INDEX same ON app_reporting.summary USING btree (id);
CREATE INDEX summary_states ON app_reporting.summary USING gin (states);

-- @array-type app.odd _odd_1
-- @array-type app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be _a_name_of_sixty_three_characters_which_is_as_long_as_one_can_b
-- @array-type app.odd_domain _odd_domain_1
-- @array-type app.odd_table _odd_table_1
-- @column odd app.odd[]
-- @column _odd app._odd[]
-- @column long app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be[]
-- @column odd_domain app.odd_domain[]
-- @column odd_table app.odd_table[]
-- @column odds app.odds
CREATE VIEW app.odd_arrays_view AS
/* body not dumped */
SELECT
  NULL::app.odd[] AS odd,
  NULL::app._odd[] AS _odd,
  NULL::app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be[] AS long,
  NULL::app.odd_domain[] AS odd_domain,
  NULL::app.odd_table[] AS odd_table,
  NULL::app.odds AS odds
WHERE false;

-- @column here app.state
-- @column there app_reporting.state
-- @column hidden elsewhere.state
CREATE VIEW app.states_view AS
/* body not dumped */
SELECT
  NULL::app.state AS here,
  NULL::app_reporting.state AS there,
  NULL::elsewhere.state AS hidden
WHERE false;

-- @column id integer
-- @column state app.state
-- @column own app_reporting.state
-- @column states app.state[]
-- @column own_states app_reporting.state[]
-- @column states_2 app.state[]
-- @column address app.address
-- @column addresses app.address[]
-- @column place app_reporting.place
-- @column customer app.customer
-- @column customers app.customer[]
-- @column amount app.amount
-- @column amounts app.amount[]
-- @column amount_array app.amounts
-- @column code app.code
-- @column codes app.code[]
-- @column code_2 app.code
-- @column checked app.checked
-- @column over_checked app.over_checked
-- @column over_over_checked app.over_over_checked
-- @column texts app.texts
-- @column texts_array app.texts[]
-- @column short_texts app.short_texts
-- @column numbers app.numbers
-- @column l app.l
-- @column over_enum app.over_enum
-- @column over_enums app.over_enums
-- @column moment app.moment
-- @column moments app.moment[]
-- @column day app.day
-- @column duration app.duration
-- @column long_duration app.long_duration
-- @column bits app.bits
-- @column whole app.whole
-- @column mixed app."Mixed Enum"
-- @column mixed_domain app."Mixed Domain"
-- @column mixed_type app."Mixed Type"
-- @column no_labels app.no_labels
-- @column no_attributes app.no_attributes
-- @column hostile app.hostile_labels
-- @column hidden_state elsewhere.state
-- @column hidden_states elsewhere.state[]
-- @column hidden_number elsewhere.number
-- @column hidden_numbers elsewhere.number[]
-- @column hidden_over_number elsewhere.over_number
-- @column hidden_address elsewhere.address
-- @column hidden_place elsewhere.place
-- @column catalog_name information_schema.sql_identifier
-- @column catalog_number information_schema.cardinal_number
CREATE VIEW app_reporting.summary_view AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::app.state AS state,
  NULL::app_reporting.state AS own,
  NULL::app.state[] AS states,
  NULL::app_reporting.state[] AS own_states,
  NULL::app.state[] AS states_2,
  NULL::app.address AS address,
  NULL::app.address[] AS addresses,
  NULL::app_reporting.place AS place,
  NULL::app.customer AS customer,
  NULL::app.customer[] AS customers,
  NULL::app.amount AS amount,
  NULL::app.amount[] AS amounts,
  NULL::app.amounts AS amount_array,
  NULL::app.code AS code,
  NULL::app.code[] AS codes,
  NULL::app.code AS code_2,
  NULL::app.checked AS checked,
  NULL::app.over_checked AS over_checked,
  NULL::app.over_over_checked AS over_over_checked,
  NULL::app.texts AS texts,
  NULL::app.texts[] AS texts_array,
  NULL::app.short_texts AS short_texts,
  NULL::app.numbers AS numbers,
  NULL::app.l AS l,
  NULL::app.over_enum AS over_enum,
  NULL::app.over_enums AS over_enums,
  NULL::app.moment AS moment,
  NULL::app.moment[] AS moments,
  NULL::app.day AS day,
  NULL::app.duration AS duration,
  NULL::app.long_duration AS long_duration,
  NULL::app.bits AS bits,
  NULL::app.whole AS whole,
  NULL::app."Mixed Enum" AS mixed,
  NULL::app."Mixed Domain" AS mixed_domain,
  NULL::app."Mixed Type" AS mixed_type,
  NULL::app.no_labels AS no_labels,
  NULL::app.no_attributes AS no_attributes,
  NULL::app.hostile_labels AS hostile,
  NULL::elsewhere.state AS hidden_state,
  NULL::elsewhere.state[] AS hidden_states,
  NULL::elsewhere.number AS hidden_number,
  NULL::elsewhere.number[] AS hidden_numbers,
  NULL::elsewhere.over_number AS hidden_over_number,
  NULL::elsewhere.address AS hidden_address,
  NULL::elsewhere.place AS hidden_place,
  NULL::information_schema.sql_identifier AS catalog_name,
  NULL::information_schema.cardinal_number AS catalog_number
WHERE false;

-- @array-type app.odd _odd_1
-- @array-type app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be _a_name_of_sixty_three_characters_which_is_as_long_as_one_can_b
-- @array-type app.odd_domain _odd_domain_1
-- @array-type app.odd_table _odd_table_1
-- @column odd app.odd[]
-- @column _odd app._odd[]
-- @column long app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be[]
-- @column odd_domain app.odd_domain[]
-- @column odd_table app.odd_table[]
-- @column odds app.odds
CREATE MATERIALIZED VIEW app.stored_odd_arrays AS
/* body not dumped */
SELECT
  NULL::app.odd[] AS odd,
  NULL::app._odd[] AS _odd,
  NULL::app.a_name_of_sixty_three_characters_which_is_as_long_as_one_can_be[] AS long,
  NULL::app.odd_domain[] AS odd_domain,
  NULL::app.odd_table[] AS odd_table,
  NULL::app.odds AS odds
WHERE false;

-- @column here app.state
-- @column there app_reporting.state
-- @column hidden elsewhere.state
CREATE MATERIALIZED VIEW app.stored_states AS
/* body not dumped */
SELECT
  NULL::app.state AS here,
  NULL::app_reporting.state AS there,
  NULL::elsewhere.state AS hidden
WHERE false;

-- @column id integer
-- @column state app.state
-- @column own app_reporting.state
-- @column states app.state[]
-- @column own_states app_reporting.state[]
-- @column states_2 app.state[]
-- @column address app.address
-- @column addresses app.address[]
-- @column place app_reporting.place
-- @column customer app.customer
-- @column customers app.customer[]
-- @column amount app.amount
-- @column amounts app.amount[]
-- @column amount_array app.amounts
-- @column code app.code
-- @column codes app.code[]
-- @column code_2 app.code
-- @column checked app.checked
-- @column over_checked app.over_checked
-- @column over_over_checked app.over_over_checked
-- @column texts app.texts
-- @column texts_array app.texts[]
-- @column short_texts app.short_texts
-- @column numbers app.numbers
-- @column l app.l
-- @column over_enum app.over_enum
-- @column over_enums app.over_enums
-- @column moment app.moment
-- @column moments app.moment[]
-- @column day app.day
-- @column duration app.duration
-- @column long_duration app.long_duration
-- @column bits app.bits
-- @column whole app.whole
-- @column mixed app."Mixed Enum"
-- @column mixed_domain app."Mixed Domain"
-- @column mixed_type app."Mixed Type"
-- @column no_labels app.no_labels
-- @column no_attributes app.no_attributes
-- @column hostile app.hostile_labels
-- @column hidden_state elsewhere.state
-- @column hidden_states elsewhere.state[]
-- @column hidden_number elsewhere.number
-- @column hidden_numbers elsewhere.number[]
-- @column hidden_over_number elsewhere.over_number
-- @column hidden_address elsewhere.address
-- @column hidden_place elsewhere.place
-- @column catalog_name information_schema.sql_identifier
-- @column catalog_number information_schema.cardinal_number
CREATE MATERIALIZED VIEW app_reporting.stored_summary AS
/* body not dumped */
SELECT
  NULL::integer AS id,
  NULL::app.state AS state,
  NULL::app_reporting.state AS own,
  NULL::app.state[] AS states,
  NULL::app_reporting.state[] AS own_states,
  NULL::app.state[] AS states_2,
  NULL::app.address AS address,
  NULL::app.address[] AS addresses,
  NULL::app_reporting.place AS place,
  NULL::app.customer AS customer,
  NULL::app.customer[] AS customers,
  NULL::app.amount AS amount,
  NULL::app.amount[] AS amounts,
  NULL::app.amounts AS amount_array,
  NULL::app.code AS code,
  NULL::app.code[] AS codes,
  NULL::app.code AS code_2,
  NULL::app.checked AS checked,
  NULL::app.over_checked AS over_checked,
  NULL::app.over_over_checked AS over_over_checked,
  NULL::app.texts AS texts,
  NULL::app.texts[] AS texts_array,
  NULL::app.short_texts AS short_texts,
  NULL::app.numbers AS numbers,
  NULL::app.l AS l,
  NULL::app.over_enum AS over_enum,
  NULL::app.over_enums AS over_enums,
  NULL::app.moment AS moment,
  NULL::app.moment[] AS moments,
  NULL::app.day AS day,
  NULL::app.duration AS duration,
  NULL::app.long_duration AS long_duration,
  NULL::app.bits AS bits,
  NULL::app.whole AS whole,
  NULL::app."Mixed Enum" AS mixed,
  NULL::app."Mixed Domain" AS mixed_domain,
  NULL::app."Mixed Type" AS mixed_type,
  NULL::app.no_labels AS no_labels,
  NULL::app.no_attributes AS no_attributes,
  NULL::app.hostile_labels AS hostile,
  NULL::elsewhere.state AS hidden_state,
  NULL::elsewhere.state[] AS hidden_states,
  NULL::elsewhere.number AS hidden_number,
  NULL::elsewhere.number[] AS hidden_numbers,
  NULL::elsewhere.over_number AS hidden_over_number,
  NULL::elsewhere.address AS hidden_address,
  NULL::elsewhere.place AS hidden_place,
  NULL::information_schema.sql_identifier AS catalog_name,
  NULL::information_schema.cardinal_number AS catalog_number
WHERE false;

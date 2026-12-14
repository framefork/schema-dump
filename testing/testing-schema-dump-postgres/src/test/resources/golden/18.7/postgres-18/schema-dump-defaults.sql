CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app.customer (
  id integer NOT NULL,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

CREATE TABLE app.not_enforced (
  total integer,
  customer_id integer,
  CONSTRAINT not_enforced_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id) NOT ENFORCED,
  CONSTRAINT not_enforced_total CHECK ((total < 11)) NOT ENFORCED
);

CREATE TABLE app.not_null_constraints (
  a integer CONSTRAINT a_not_null NOT NULL,
  b integer CONSTRAINT b_not_null NOT NULL NO INHERIT,
  c integer CONSTRAINT c_not_null NOT NULL,
  d integer CONSTRAINT d_not_null NOT NULL
);

CREATE TABLE app.period_key (
  id integer NOT NULL,
  period tstzrange NOT NULL,
  CONSTRAINT period_key_pk PRIMARY KEY (id, period WITHOUT OVERLAPS)
);

CREATE TABLE app.period_user (
  key_id integer,
  period tstzrange,
  CONSTRAINT period_user_fk FOREIGN KEY (key_id, PERIOD period) REFERENCES app.period_key(id, PERIOD period)
);

CREATE TABLE app.temporal (
  id integer NOT NULL,
  valid tstzrange NOT NULL,
  name text,
  CONSTRAINT temporal_pk PRIMARY KEY (id, valid WITHOUT OVERLAPS),
  CONSTRAINT temporal_name UNIQUE (name, valid WITHOUT OVERLAPS)
);

CREATE TABLE app.temporal_user (
  id integer,
  valid tstzrange,
  temporal_id integer,
  CONSTRAINT temporal_fk FOREIGN KEY (temporal_id, PERIOD valid) REFERENCES app.temporal(id, PERIOD valid)
);

CREATE TABLE app.uuids (
  id uuid NOT NULL DEFAULT uuidv7(),
  CONSTRAINT uuids_pkey PRIMARY KEY (id)
);

CREATE TABLE app.virtual (
  a integer,
  b integer GENERATED ALWAYS AS ((a + 1)) VIRTUAL,
  c text GENERATED ALWAYS AS (('x'::text || (a)::text)) VIRTUAL,
  d integer GENERATED ALWAYS AS ((a + 2)) VIRTUAL
);

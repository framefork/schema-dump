SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app.ambiguous (
  id integer NOT NULL,
  a integer NOT NULL,
  b integer NOT NULL,
  CONSTRAINT ambiguous_pkey PRIMARY KEY (id),
  CONSTRAINT ambiguous_ab UNIQUE (a, b),
  CONSTRAINT ambiguous_ba UNIQUE (b, a)
);
CREATE UNIQUE INDEX ambiguous_index ON app.ambiguous USING btree (a, b);

CREATE TABLE app.ambiguous_user (
  x integer,
  w integer,
  y integer,
  z integer
);

CREATE TABLE app.customer (
  id integer NOT NULL,
  region integer,
  code integer,
  CONSTRAINT customer_pkey PRIMARY KEY (id),
  CONSTRAINT customer_region_code UNIQUE (region, code)
);

CREATE TABLE app.cycle (
  a integer,
  b integer,
  c integer,
  CONSTRAINT cycle_key UNIQUE (a, b, c)
);

CREATE TABLE app.cycle_user (
  x integer,
  y integer,
  z integer
);

CREATE TABLE app.index_first (
  a integer NOT NULL,
  b integer NOT NULL,
  CONSTRAINT index_first_key UNIQUE (a, b)
);
CREATE UNIQUE INDEX index_first_index ON app.index_first USING btree (a, b);

CREATE TABLE app.index_first_user (
  a integer,
  b integer
);

CREATE TABLE app.invoice (
  id integer NOT NULL,
  customer_id integer,
  customer_code integer,
  customer_region integer,
  total integer,
  CONSTRAINT invoice_pkey PRIMARY KEY (id),
  CONSTRAINT positive CHECK ((total > 2))
);

CREATE TABLE app.note (
  id integer,
  body text,
  CONSTRAINT fk_code_region UNIQUE (id),
  CONSTRAINT note_pair CHECK ((((id > 0) AND (body <> ')'::text)) OR (id IS NULL))),
  CONSTRAINT orders_pkey_check CHECK ((body <> 'CHECK me'::text))
);

CREATE TABLE app.options (
  id integer NOT NULL,
  deferred integer,
  one_null integer,
  several integer,
  more integer,
  ranges int4range,
  CONSTRAINT options_pkey PRIMARY KEY (id) DEFERRABLE,
  CONSTRAINT options_deferred UNIQUE (deferred) DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT options_included UNIQUE (several) INCLUDE (more),
  CONSTRAINT options_nulls UNIQUE NULLS NOT DISTINCT (one_null),
  CONSTRAINT options_exclude EXCLUDE USING gist (ranges WITH &&),
  CONSTRAINT "Options Mixed, (Case)" CHECK ((more > 0)),
  CONSTRAINT options_no_inherit CHECK ((several > 0)) NO INHERIT
);

CREATE TABLE app.options_user (
  customer_region integer,
  customer_code integer
);

CREATE TABLE app.orders (
  id integer NOT NULL,
  customer_id integer,
  total integer,
  CONSTRAINT orders_pkey PRIMARY KEY (id),
  CONSTRAINT positive CHECK ((total > 1))
);

CREATE TABLE app.repeated (
  x integer,
  y integer,
  CONSTRAINT repeated_key UNIQUE (x, y) INCLUDE (y, y)
);

CREATE TABLE app.repeated_user (
  a integer
);

CREATE TABLE app.slug (
  slug text NOT NULL
);
CREATE UNIQUE INDEX slug_unique ON app.slug USING btree (slug);

CREATE TABLE app.unread (
  slug text,
  customer_id integer
);

CREATE TABLE app_reporting.customer (
  id integer NOT NULL,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

CREATE TABLE app_reporting.visit (
  id integer NOT NULL,
  customer_id integer,
  previous integer,
  total integer,
  CONSTRAINT visit_pkey PRIMARY KEY (id),
  CONSTRAINT positive CHECK ((total > 3))
);

ALTER TABLE app.ambiguous ADD CONSTRAINT ambiguous_id UNIQUE (id);

ALTER TABLE app.note ADD CONSTRAINT note_not_valid CHECK ((id < 10)) NOT VALID;

ALTER TABLE app.ambiguous_user ADD CONSTRAINT ambiguous_user_w_fkey FOREIGN KEY (w) REFERENCES app.ambiguous(id);

ALTER TABLE app.ambiguous_user ADD CONSTRAINT ambiguous_user_x_fkey FOREIGN KEY (x) REFERENCES app.ambiguous(id);

ALTER TABLE app.ambiguous_user ADD CONSTRAINT fk_ab FOREIGN KEY (y, z) REFERENCES app.ambiguous(a, b) ON DELETE CASCADE;

ALTER TABLE app.ambiguous_user ADD CONSTRAINT fk_ba FOREIGN KEY (y, z) REFERENCES app.ambiguous(b, a);

ALTER TABLE app.cycle_user ADD CONSTRAINT cycle_user_fk FOREIGN KEY (x, y, z) REFERENCES app.cycle(b, c, a);

ALTER TABLE app.index_first_user ADD CONSTRAINT fk_index_first FOREIGN KEY (b, a) REFERENCES app.index_first(b, a) ON UPDATE SET NULL ON DELETE CASCADE;

ALTER TABLE app.invoice ADD CONSTRAINT fk_code_region FOREIGN KEY (customer_code, customer_region) REFERENCES app.customer(code, region);

ALTER TABLE app.invoice ADD CONSTRAINT fk_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id) ON UPDATE SET NULL;

ALTER TABLE app.options_user ADD CONSTRAINT fk_not_valid FOREIGN KEY (customer_region) REFERENCES app.customer(id) NOT VALID;

ALTER TABLE app.options_user ADD CONSTRAINT fk_options FOREIGN KEY (customer_region, customer_code) REFERENCES app.customer(region, code) ON UPDATE CASCADE ON DELETE SET NULL (customer_code) DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE app.options_user ADD CONSTRAINT fk_set_default FOREIGN KEY (customer_code) REFERENCES app.customer(id) ON UPDATE RESTRICT ON DELETE SET DEFAULT;

ALTER TABLE app.orders ADD CONSTRAINT fk_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id) ON DELETE CASCADE;

ALTER TABLE app.repeated_user ADD CONSTRAINT repeated_user_fk FOREIGN KEY (a, a) REFERENCES app.repeated(x, y);

ALTER TABLE app.unread ADD CONSTRAINT fk_elsewhere FOREIGN KEY (customer_id) REFERENCES elsewhere.customer(id);

ALTER TABLE app.unread ADD CONSTRAINT fk_unique_index FOREIGN KEY (slug) REFERENCES app.slug(slug);

ALTER TABLE app_reporting.visit ADD CONSTRAINT fk_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id);

ALTER TABLE app_reporting.visit ADD CONSTRAINT visit_previous_fkey FOREIGN KEY (previous) REFERENCES app_reporting.visit(id);

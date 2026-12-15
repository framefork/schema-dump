SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.customer (
  id bigint NOT NULL,
  last_order_id bigint,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

CREATE TABLE app."order" (
  id bigint NOT NULL,
  customer_id bigint NOT NULL,
  CONSTRAINT order_pkey PRIMARY KEY (id)
);

ALTER TABLE app.customer ADD CONSTRAINT customer_last_order_fk FOREIGN KEY (last_order_id) REFERENCES app."order"(id) DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE app."order" ADD CONSTRAINT order_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES app.customer(id);

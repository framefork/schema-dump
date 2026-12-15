CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.customer (
  id bigint NOT NULL,
  last_order_id bigint,
  CONSTRAINT customer_pkey PRIMARY KEY (id),
  CONSTRAINT customer_last_order_fk FOREIGN KEY (last_order_id) REFERENCES app."order"(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE app."order" (
  id bigint NOT NULL,
  customer_id bigint NOT NULL,
  CONSTRAINT order_pkey PRIMARY KEY (id),
  CONSTRAINT order_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES app.customer(id)
);

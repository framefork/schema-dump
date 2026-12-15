-- Two tables that reference each other, which load only with a foreign key added after both tables.
CREATE SCHEMA app;

CREATE TABLE app.customer (
  id bigint PRIMARY KEY,
  last_order_id bigint
);

CREATE TABLE app."order" (
  id bigint PRIMARY KEY,
  customer_id bigint NOT NULL REFERENCES app.customer (id)
);

ALTER TABLE app.customer ADD CONSTRAINT customer_last_order_fk FOREIGN KEY (last_order_id) REFERENCES app."order" (id) DEFERRABLE INITIALLY DEFERRED;

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TABLE app.child (
  id integer NOT NULL,
  name text,
  customer_id integer,
  extra integer,
  CONSTRAINT parent_name CHECK ((name <> ''::text))
) INHERITS (app.parent);

CREATE TABLE app.child_of_two (
  id integer NOT NULL,
  name text,
  customer_id integer,
  z integer,
  CONSTRAINT parent_name CHECK ((name <> ''::text))
) INHERITS (app.parent, app.other_parent);

CREATE TABLE app.customer (
  id integer NOT NULL,
  CONSTRAINT customer_pkey PRIMARY KEY (id)
);

CREATE TABLE app.event (
  id integer NOT NULL,
  day date NOT NULL,
  customer_id integer,
  size integer,
  CONSTRAINT event_pkey PRIMARY KEY (id, day),
  CONSTRAINT event_day_size_id_key UNIQUE (day, size, id),
  CONSTRAINT event_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT event_size CHECK ((size > 0))
) PARTITION BY RANGE (day);
CREATE INDEX event_size_index ON ONLY app.event USING btree (size);

CREATE TABLE app.event_2024 (
  id integer NOT NULL,
  day date NOT NULL,
  customer_id integer,
  size integer,
  CONSTRAINT event_2024_pkey PRIMARY KEY (id, day),
  CONSTRAINT event_2024_day_size_id_key UNIQUE (day, size, id),
  CONSTRAINT event_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT event_size CHECK ((size > 0))
);
CREATE INDEX event_2024_size_idx ON app.event_2024 USING btree (size);
ALTER TABLE ONLY app.event ATTACH PARTITION app.event_2024 FOR VALUES FROM ('2024-01-01') TO ('2025-01-01');
COMMENT ON TABLE app.event_2024 IS 'one partition';

CREATE TABLE app.event_2025 (
  id integer NOT NULL,
  day date NOT NULL,
  customer_id integer,
  size integer,
  CONSTRAINT event_2025_pkey PRIMARY KEY (id, day),
  CONSTRAINT event_2025_day_size_id_key UNIQUE (day, size, id),
  CONSTRAINT event_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT event_size CHECK ((size > 0))
) PARTITION BY LIST (id);
CREATE INDEX event_2025_size_idx ON ONLY app.event_2025 USING btree (size);
ALTER TABLE ONLY app.event ATTACH PARTITION app.event_2025 FOR VALUES FROM ('2025-01-01') TO ('2026-01-01');

CREATE TABLE app.event_2025_1 (
  id integer NOT NULL,
  day date NOT NULL,
  customer_id integer,
  size integer,
  CONSTRAINT event_2025_1_pkey PRIMARY KEY (id, day),
  CONSTRAINT event_2025_1_day_size_id_key UNIQUE (day, size, id),
  CONSTRAINT event_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT event_size CHECK ((size > 0))
);
CREATE INDEX event_2025_1_size_idx ON app.event_2025_1 USING btree (size);
ALTER TABLE ONLY app.event_2025 ATTACH PARTITION app.event_2025_1 FOR VALUES IN (1);

-- @constraint event_note_event_id_event_day_fkey FOREIGN KEY (event_id, event_day) REFERENCES app.event_2024(id, day) ON DELETE CASCADE
-- @constraint event_note_event_id_event_day_fkey1 FOREIGN KEY (event_id, event_day) REFERENCES app.event_2025(id, day) ON DELETE CASCADE
-- @constraint event_note_event_id_event_day_fkey2 FOREIGN KEY (event_id, event_day) REFERENCES app.event_2025_1(id, day) ON DELETE CASCADE
-- @constraint event_note_event_id_event_day_fkey3 FOREIGN KEY (event_id, event_day) REFERENCES app_reporting.event_rest(id, day) ON DELETE CASCADE
CREATE TABLE app.event_note (
  id integer NOT NULL,
  event_id integer,
  event_day date,
  CONSTRAINT event_note_pkey PRIMARY KEY (id),
  CONSTRAINT event_note_event FOREIGN KEY (event_id, event_day) REFERENCES app.event(id, day) ON DELETE CASCADE
);

-- @constraint event_part_event_id_event_day_fkey FOREIGN KEY (event_id, event_day) REFERENCES app.event_2024(id, day)
-- @constraint event_part_event_id_event_day_fkey1 FOREIGN KEY (event_id, event_day) REFERENCES app.event_2025(id, day)
-- @constraint event_part_event_id_event_day_fkey2 FOREIGN KEY (event_id, event_day) REFERENCES app.event_2025_1(id, day)
-- @constraint event_part_event_id_event_day_fkey3 FOREIGN KEY (event_id, event_day) REFERENCES app_reporting.event_rest(id, day)
CREATE TABLE app.event_part (
  id integer,
  event_id integer,
  event_day date,
  CONSTRAINT event_part_event FOREIGN KEY (event_id, event_day) REFERENCES app.event(id, day)
) PARTITION BY HASH (id);

CREATE TABLE app.event_part_0 (
  id integer,
  event_id integer,
  event_day date,
  CONSTRAINT event_part_event FOREIGN KEY (event_id, event_day) REFERENCES app.event(id, day)
);
ALTER TABLE ONLY app.event_part ATTACH PARTITION app.event_part_0 FOR VALUES WITH (modulus 2, remainder 0);

CREATE TABLE app.event_part_1 (
  id integer,
  event_id integer,
  event_day date,
  CONSTRAINT event_part_event FOREIGN KEY (event_id, event_day) REFERENCES app.event(id, day)
);
ALTER TABLE ONLY app.event_part ATTACH PARTITION app.event_part_1 FOR VALUES WITH (modulus 2, remainder 1);

CREATE TABLE app.hashed (
  a integer,
  b text
) PARTITION BY HASH (a);

CREATE TABLE app.hashed_0 (
  b text,
  a integer
);
ALTER TABLE ONLY app.hashed ATTACH PARTITION app.hashed_0 FOR VALUES WITH (modulus 2, remainder 0);

CREATE TABLE app.other_parent (
  z integer
);

CREATE TABLE app.parent (
  id integer NOT NULL,
  name text,
  customer_id integer,
  CONSTRAINT parent_pkey PRIMARY KEY (id),
  CONSTRAINT parent_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT parent_name CHECK ((name <> ''::text))
);

CREATE TABLE app_reporting.child (
  id integer NOT NULL,
  name text,
  customer_id integer,
  CONSTRAINT parent_name CHECK ((name <> ''::text))
) INHERITS (app.parent);

CREATE TABLE app_reporting.event_rest (
  id integer NOT NULL,
  day date NOT NULL,
  customer_id integer,
  size integer,
  CONSTRAINT event_rest_pkey PRIMARY KEY (id, day),
  CONSTRAINT event_rest_day_size_id_key UNIQUE (day, size, id),
  CONSTRAINT event_customer FOREIGN KEY (customer_id) REFERENCES app.customer(id),
  CONSTRAINT event_size CHECK ((size > 0))
);
CREATE INDEX event_rest_size_idx ON app_reporting.event_rest USING btree (size);
ALTER TABLE ONLY app.event ATTACH PARTITION app_reporting.event_rest DEFAULT;

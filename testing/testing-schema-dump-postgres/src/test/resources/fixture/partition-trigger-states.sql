-- A trigger of a partitioned table that fires otherwise on some of its partitions, two levels deep.
-- schemas: app, parts
CREATE SCHEMA app;
CREATE SCHEMA parts;

CREATE TABLE app.ev (
  id int NOT NULL,
  kind text,
  day date NOT NULL
) PARTITION BY RANGE (day);

CREATE TABLE parts.ev_2024 PARTITION OF app.ev FOR VALUES FROM ('2024-01-01') TO ('2025-01-01') PARTITION BY LIST (kind);
CREATE TABLE parts.ev_2024_a PARTITION OF parts.ev_2024 FOR VALUES IN ('a');
CREATE TABLE parts.ev_2024_b PARTITION OF parts.ev_2024 FOR VALUES IN ('b');
CREATE TABLE app.ev_default PARTITION OF app.ev DEFAULT;

CREATE FUNCTION app.trg() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RETURN NEW; END$$;

CREATE TRIGGER ev_row BEFORE INSERT OR UPDATE OF kind ON app.ev FOR EACH ROW WHEN (NEW.kind IS NOT NULL) EXECUTE FUNCTION app.trg();
ALTER TABLE ONLY parts.ev_2024_a DISABLE TRIGGER ev_row;
ALTER TABLE ONLY app.ev_default ENABLE ALWAYS TRIGGER ev_row;

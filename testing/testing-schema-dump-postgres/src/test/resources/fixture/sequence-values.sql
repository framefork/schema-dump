-- Sequences that were used, whose current values the default options leave out.
CREATE SCHEMA app;

CREATE SEQUENCE app.used CACHE 10;
SELECT setval('app.used', 42);

CREATE SEQUENCE app.not_called;
SELECT setval('app.not_called', 7, false);

CREATE TABLE app.numbered (
  id bigserial PRIMARY KEY
);
SELECT setval('app.numbered_id_seq', 100);

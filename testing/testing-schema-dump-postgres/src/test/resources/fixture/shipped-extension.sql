-- Extensions that the image ships, in the schema of the objects that use them.
CREATE SCHEMA app;
CREATE EXTENSION citext SCHEMA app;
CREATE EXTENSION pg_trgm SCHEMA app;

CREATE TABLE app.account (
  id bigint PRIMARY KEY,
  email app.citext NOT NULL UNIQUE
);

CREATE INDEX account_email_trgm ON app.account USING gin ((email::text) app.gin_trgm_ops);

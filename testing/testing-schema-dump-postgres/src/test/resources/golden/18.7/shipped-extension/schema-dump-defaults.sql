SET check_function_bodies = off;
SET client_min_messages = warning;
SET search_path = "$user", public;

CREATE SCHEMA IF NOT EXISTS app;

CREATE EXTENSION IF NOT EXISTS citext WITH SCHEMA app;

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA app;

CREATE TABLE app.account (
  id bigint NOT NULL,
  email app.citext NOT NULL,
  CONSTRAINT account_pkey PRIMARY KEY (id),
  CONSTRAINT account_email_key UNIQUE (email)
);
CREATE INDEX account_email_trgm ON app.account USING gin (((email)::text) app.gin_trgm_ops);

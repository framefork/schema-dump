CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.account (
  id bigint NOT NULL,
  email app.citext NOT NULL,
  CONSTRAINT account_pkey PRIMARY KEY (id),
  CONSTRAINT account_email_key UNIQUE (email)
);
CREATE INDEX account_email_trgm ON app.account USING gin (((email)::text) app.gin_trgm_ops);

-- Two overloads whose OIDs have a different number of digits: the first is below 100000, the second above, so sorting the OIDs as text puts the
-- second first. It loads last, as its loop takes the OIDs up to 100000 for the whole cluster.
CREATE SCHEMA app;
CREATE SCHEMA app_reporting;
CREATE FUNCTION app.over(a int) RETURNS int LANGUAGE sql AS 'SELECT 1';
DO $$ BEGIN WHILE pg_nextoid('pg_proc', 'oid', 'pg_proc_oid_index')::int8 < 100000 LOOP END LOOP; END $$;
CREATE FUNCTION app.over(b text) RETURNS text LANGUAGE sql AS 'SELECT 1::text';

CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

-- @overload 2
CREATE FUNCTION app.over(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

-- @overload 1
CREATE FUNCTION app.over(b text) RETURNS text
 LANGUAGE sql
AS $function$SELECT 1::text$function$;

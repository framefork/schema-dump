CREATE SCHEMA IF NOT EXISTS app;

CREATE SCHEMA IF NOT EXISTS app_reporting;

CREATE TYPE app.pair AS (
  a app.tiny_state,
  b app.tiny_amount,
  c app.tiny_pair,
  d app.hstore
);

CREATE TYPE app.tiny_pair AS (
  a app.tiny_state,
  b app.tiny_amount
);

CREATE TYPE app.tiny_span AS RANGE (SUBTYPE = double precision, MULTIRANGE_TYPE_NAME = app.tiny_span_multirange);

CREATE TYPE app.tiny_state AS ENUM ('a', 'b');
COMMENT ON TYPE app.tiny_state IS 'of the extension';

CREATE TYPE app_reporting.tiny_state AS ENUM ('x');

CREATE DOMAIN app.own AS app.tiny_amount
  CONSTRAINT own_check CHECK (((VALUE)::numeric < (9)::numeric));

CREATE DOMAIN app.tiny_amount AS numeric(7,2) NOT NULL
  CONSTRAINT tiny_amount_check CHECK ((VALUE > (0)::numeric));

CREATE DOMAIN app.tiny_list AS integer[];

CREATE DOMAIN app.tiny_over AS app.tiny_amount;

CREATE SEQUENCE app.tiny_seq AS bigint START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 9223372036854775807;

CREATE SEQUENCE app.tiny_table_id_seq AS integer START 1 INCREMENT 1 MINVALUE 1 MAXVALUE 2147483647;

CREATE TABLE app.child (
  id integer NOT NULL DEFAULT nextval('app.tiny_table_id_seq'::regclass),
  code text NOT NULL,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  amount app.tiny_amount,
  more integer
) INHERITS (app.tiny_table);

CREATE TABLE app.svals (
  entry integer NOT NULL,
  CONSTRAINT svals_pkey PRIMARY KEY (entry)
);

CREATE TABLE app.tiny_as_table (
  entry integer NOT NULL,
  CONSTRAINT tiny_as_table_pkey PRIMARY KEY (entry)
);

CREATE TABLE app.tiny_rowtype (
  id integer,
  amount app.tiny_amount,
  matrix integer[][]
);

CREATE TABLE app.tiny_table (
  id integer NOT NULL DEFAULT nextval('app.tiny_table_id_seq'::regclass),
  code text NOT NULL,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  amount app.tiny_amount,
  CONSTRAINT tiny_table_pkey PRIMARY KEY (id),
  CONSTRAINT tiny_table_code_key UNIQUE (code)
);
CREATE INDEX tiny_index ON app.tiny_table USING btree (amount);
COMMENT ON TABLE app.tiny_table IS 'of the extension';

CREATE TABLE app.uses (
  id integer NOT NULL,
  owner integer,
  state app.tiny_state DEFAULT 'a'::app.tiny_state,
  states app.tiny_state[],
  amount app.tiny_amount,
  over app.tiny_over,
  list app.tiny_list,
  amounts app.tiny_amount[],
  pair app.tiny_pair,
  pairs app.tiny_pair[],
  span app.tiny_span,
  attrs app.hstore,
  email elsewhere.citext NOT NULL,
  emails elsewhere.citext[],
  entry app.tiny_table,
  n integer DEFAULT nextval('app.tiny_seq'::regclass),
  name text,
  CONSTRAINT uses_pkey PRIMARY KEY (id),
  CONSTRAINT uses_email_key UNIQUE (email),
  CONSTRAINT uses_owner_fkey FOREIGN KEY (owner) REFERENCES app.tiny_table(id)
);
CREATE INDEX uses_name ON app.uses USING gin (name app.gin_trgm_ops);

CREATE TABLE app_reporting.tiny_table (
  id integer NOT NULL,
  CONSTRAINT tiny_table_pkey PRIMARY KEY (id)
);

CREATE FUNCTION app.akeys(app.hstore) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_akeys$function$;

CREATE FUNCTION app.avals(app.hstore) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_avals$function$;

-- @overload 5
CREATE FUNCTION app.cube(app.cube, double precision) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_c_f8$function$;

-- @overload 6
CREATE FUNCTION app.cube(app.cube, double precision, double precision) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_c_f8_f8$function$;

-- @overload 3
CREATE FUNCTION app.cube(double precision) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_f8$function$;

-- @overload 4
CREATE FUNCTION app.cube(double precision, double precision) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_f8_f8$function$;

-- @overload 2
CREATE FUNCTION app.cube(double precision[]) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_a_f8$function$;

-- @overload 1
CREATE FUNCTION app.cube(double precision[], double precision[]) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_a_f8_f8$function$;

CREATE FUNCTION app.cube_cmp(app.cube, app.cube) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_cmp$function$;
COMMENT ON FUNCTION app.cube_cmp(app.cube, app.cube) IS 'btree comparison function';

CREATE FUNCTION app.cube_contained(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_contained$function$;
COMMENT ON FUNCTION app.cube_contained(app.cube, app.cube) IS 'contained in';

CREATE FUNCTION app.cube_contains(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_contains$function$;
COMMENT ON FUNCTION app.cube_contains(app.cube, app.cube) IS 'contains';

CREATE FUNCTION app.cube_coord(app.cube, integer) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_coord$function$;

CREATE FUNCTION app.cube_coord_llur(app.cube, integer) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_coord_llur$function$;

CREATE FUNCTION app.cube_dim(app.cube) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_dim$function$;

CREATE FUNCTION app.cube_distance(app.cube, app.cube) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_distance$function$;

CREATE FUNCTION app.cube_enlarge(app.cube, double precision, integer) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_enlarge$function$;

CREATE FUNCTION app.cube_eq(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_eq$function$;
COMMENT ON FUNCTION app.cube_eq(app.cube, app.cube) IS 'same as';

CREATE FUNCTION app.cube_ge(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_ge$function$;
COMMENT ON FUNCTION app.cube_ge(app.cube, app.cube) IS 'greater than or equal to';

CREATE FUNCTION app.cube_gt(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_gt$function$;
COMMENT ON FUNCTION app.cube_gt(app.cube, app.cube) IS 'greater than';

CREATE FUNCTION app.cube_in(cstring) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_in$function$;

CREATE FUNCTION app.cube_inter(app.cube, app.cube) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_inter$function$;

CREATE FUNCTION app.cube_is_point(app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_is_point$function$;

CREATE FUNCTION app.cube_le(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_le$function$;
COMMENT ON FUNCTION app.cube_le(app.cube, app.cube) IS 'lower than or equal to';

CREATE FUNCTION app.cube_ll_coord(app.cube, integer) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_ll_coord$function$;

CREATE FUNCTION app.cube_lt(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_lt$function$;
COMMENT ON FUNCTION app.cube_lt(app.cube, app.cube) IS 'lower than';

CREATE FUNCTION app.cube_ne(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_ne$function$;
COMMENT ON FUNCTION app.cube_ne(app.cube, app.cube) IS 'different';

CREATE FUNCTION app.cube_out(app.cube) RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_out$function$;

CREATE FUNCTION app.cube_overlap(app.cube, app.cube) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_overlap$function$;
COMMENT ON FUNCTION app.cube_overlap(app.cube, app.cube) IS 'overlaps';

CREATE FUNCTION app.cube_recv(internal) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_recv$function$;

CREATE FUNCTION app.cube_send(app.cube) RETURNS bytea
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_send$function$;

CREATE FUNCTION app.cube_size(app.cube) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_size$function$;

CREATE FUNCTION app.cube_subset(app.cube, integer[]) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_subset$function$;

CREATE FUNCTION app.cube_union(app.cube, app.cube) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_union$function$;

CREATE FUNCTION app.cube_ur_coord(app.cube, integer) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$cube_ur_coord$function$;

CREATE FUNCTION app.defined(app.hstore, text) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_defined$function$;

-- @overload 3
CREATE FUNCTION app.delete(app.hstore, app.hstore) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_delete_hstore$function$;

-- @overload 1
CREATE FUNCTION app.delete(app.hstore, text) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_delete$function$;

-- @overload 2
CREATE FUNCTION app.delete(app.hstore, text[]) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_delete_array$function$;

CREATE FUNCTION app.distance_chebyshev(app.cube, app.cube) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$distance_chebyshev$function$;

CREATE FUNCTION app.distance_taxicab(app.cube, app.cube) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$distance_taxicab$function$;

-- @overload 1
-- @table
CREATE FUNCTION app.each(hs app.hstore, OUT key text, OUT value text) RETURNS SETOF record
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_each$function$;

-- @overload 2
CREATE FUNCTION app.each(z integer) RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.exist(app.hstore, text) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_exists$function$;

CREATE FUNCTION app.exists_all(app.hstore, text[]) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_exists_all$function$;

CREATE FUNCTION app.exists_any(app.hstore, text[]) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_exists_any$function$;

CREATE FUNCTION app.fetchval(app.hstore, text) RETURNS text
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_fetchval$function$;

CREATE FUNCTION app.g_cube_consistent(internal, app.cube, smallint, oid, internal) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_consistent$function$;

CREATE FUNCTION app.g_cube_distance(internal, app.cube, smallint, oid, internal) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_distance$function$;

CREATE FUNCTION app.g_cube_penalty(internal, internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_penalty$function$;

CREATE FUNCTION app.g_cube_picksplit(internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_picksplit$function$;

CREATE FUNCTION app.g_cube_same(app.cube, app.cube, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_same$function$;

CREATE FUNCTION app.g_cube_union(internal, internal) RETURNS app.cube
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/cube', $function$g_cube_union$function$;

CREATE FUNCTION app.ghstore_compress(internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_compress$function$;

CREATE FUNCTION app.ghstore_consistent(internal, app.hstore, smallint, oid, internal) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_consistent$function$;

CREATE FUNCTION app.ghstore_decompress(internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_decompress$function$;

CREATE FUNCTION app.ghstore_in(cstring) RETURNS app.ghstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_in$function$;

CREATE FUNCTION app.ghstore_options(internal) RETURNS void
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$ghstore_options$function$;

CREATE FUNCTION app.ghstore_out(app.ghstore) RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_out$function$;

CREATE FUNCTION app.ghstore_penalty(internal, internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_penalty$function$;

CREATE FUNCTION app.ghstore_picksplit(internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_picksplit$function$;

CREATE FUNCTION app.ghstore_same(app.ghstore, app.ghstore, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_same$function$;

CREATE FUNCTION app.ghstore_union(internal, internal) RETURNS app.ghstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$ghstore_union$function$;

CREATE FUNCTION app.gin_consistent_hstore(internal, smallint, app.hstore, integer, internal, internal) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$gin_consistent_hstore$function$;

CREATE FUNCTION app.gin_extract_hstore(app.hstore, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$gin_extract_hstore$function$;

CREATE FUNCTION app.gin_extract_hstore_query(app.hstore, internal, smallint, internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$gin_extract_hstore_query$function$;

CREATE FUNCTION app.gin_extract_query_trgm(text, internal, smallint, internal, internal, internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gin_extract_query_trgm$function$;

CREATE FUNCTION app.gin_extract_value_trgm(text, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gin_extract_value_trgm$function$;

CREATE FUNCTION app.gin_trgm_consistent(internal, smallint, text, integer, internal, internal, internal, internal) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gin_trgm_consistent$function$;

CREATE FUNCTION app.gin_trgm_triconsistent(internal, smallint, text, integer, internal, internal, internal) RETURNS "char"
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gin_trgm_triconsistent$function$;

CREATE FUNCTION app.gtrgm_compress(internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_compress$function$;

CREATE FUNCTION app.gtrgm_consistent(internal, text, smallint, oid, internal) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_consistent$function$;

CREATE FUNCTION app.gtrgm_decompress(internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_decompress$function$;

CREATE FUNCTION app.gtrgm_distance(internal, text, smallint, oid, internal) RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_distance$function$;

CREATE FUNCTION app.gtrgm_in(cstring) RETURNS app.gtrgm
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_in$function$;

CREATE FUNCTION app.gtrgm_options(internal) RETURNS void
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/pg_trgm', $function$gtrgm_options$function$;

CREATE FUNCTION app.gtrgm_out(app.gtrgm) RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_out$function$;

CREATE FUNCTION app.gtrgm_penalty(internal, internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_penalty$function$;

CREATE FUNCTION app.gtrgm_picksplit(internal, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_picksplit$function$;

CREATE FUNCTION app.gtrgm_same(app.gtrgm, app.gtrgm, internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_same$function$;

CREATE FUNCTION app.gtrgm_union(internal, internal) RETURNS app.gtrgm
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$gtrgm_union$function$;

CREATE FUNCTION app.hs_concat(app.hstore, app.hstore) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_concat$function$;

CREATE FUNCTION app.hs_contained(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_contained$function$;

CREATE FUNCTION app.hs_contains(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_contains$function$;

-- @overload 4
CREATE FUNCTION app.hstore(record) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$hstore_from_record$function$;

-- @overload 1
CREATE FUNCTION app.hstore(text, text) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$hstore_from_text$function$;

-- @overload 3
CREATE FUNCTION app.hstore(text[]) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_from_array$function$;

-- @overload 2
CREATE FUNCTION app.hstore(text[], text[]) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$hstore_from_arrays$function$;

CREATE FUNCTION app.hstore_cmp(app.hstore, app.hstore) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_cmp$function$;

CREATE FUNCTION app.hstore_eq(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_eq$function$;

CREATE FUNCTION app.hstore_ge(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_ge$function$;

CREATE FUNCTION app.hstore_gt(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_gt$function$;

CREATE FUNCTION app.hstore_hash(app.hstore) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_hash$function$;

CREATE FUNCTION app.hstore_hash_extended(app.hstore, bigint) RETURNS bigint
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_hash_extended$function$;

CREATE FUNCTION app.hstore_in(cstring) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_in$function$;

CREATE FUNCTION app.hstore_le(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_le$function$;

CREATE FUNCTION app.hstore_lt(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_lt$function$;

CREATE FUNCTION app.hstore_ne(app.hstore, app.hstore) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_ne$function$;

CREATE FUNCTION app.hstore_out(app.hstore) RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_out$function$;

CREATE FUNCTION app.hstore_recv(internal) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_recv$function$;

CREATE FUNCTION app.hstore_send(app.hstore) RETURNS bytea
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_send$function$;

CREATE FUNCTION app.hstore_subscript_handler(internal) RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_subscript_handler$function$;

CREATE FUNCTION app.hstore_to_array(app.hstore) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_array$function$;

CREATE FUNCTION app.hstore_to_json(app.hstore) RETURNS json
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_json$function$;

CREATE FUNCTION app.hstore_to_json_loose(app.hstore) RETURNS json
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_json_loose$function$;

CREATE FUNCTION app.hstore_to_jsonb(app.hstore) RETURNS jsonb
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_jsonb$function$;

CREATE FUNCTION app.hstore_to_jsonb_loose(app.hstore) RETURNS jsonb
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_jsonb_loose$function$;

CREATE FUNCTION app.hstore_to_matrix(app.hstore) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_to_matrix$function$;

CREATE FUNCTION app.hstore_version_diag(app.hstore) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_version_diag$function$;

CREATE FUNCTION app.isdefined(app.hstore, text) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_defined$function$;

CREATE FUNCTION app.isexists(app.hstore, text) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_exists$function$;

CREATE FUNCTION app.populate_record(anyelement, app.hstore) RETURNS anyelement
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$hstore_populate_record$function$;

CREATE FUNCTION app.row_pairs() RETURNS SETOF app.tiny_pair
 LANGUAGE sql
AS $function$SELECT NULL::app.tiny_pair$function$;

CREATE FUNCTION app.row_states() RETURNS SETOF app.tiny_state
 LANGUAGE sql
AS $function$SELECT 'a'::app.tiny_state$function$;

CREATE FUNCTION app.row_types() RETURNS SETOF app.tiny_rowtype
 LANGUAGE sql
AS $function$SELECT * FROM app.tiny_rowtype$function$;

CREATE FUNCTION app.row_views() RETURNS SETOF app.tiny_view
 LANGUAGE sql
AS $function$SELECT * FROM app.tiny_view$function$;

CREATE FUNCTION app.set_limit(real) RETURNS real
 LANGUAGE c
 STRICT
AS '$libdir/pg_trgm', $function$set_limit$function$;

CREATE FUNCTION app.show_limit() RETURNS real
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$show_limit$function$;

CREATE FUNCTION app.show_trgm(text) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$show_trgm$function$;

-- @overload 2
CREATE FUNCTION app.similarity(a integer, b integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

-- @overload 1
CREATE FUNCTION app.similarity(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$similarity$function$;

CREATE FUNCTION app.similarity_dist(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$similarity_dist$function$;

CREATE FUNCTION app.similarity_op(text, text) RETURNS boolean
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$similarity_op$function$;

CREATE FUNCTION app.skeys(app.hstore) RETURNS SETOF text
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_skeys$function$;

CREATE FUNCTION app.slice(app.hstore, text[]) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_slice_to_hstore$function$;

CREATE FUNCTION app.slice_array(app.hstore, text[]) RETURNS text[]
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_slice_to_array$function$;

CREATE FUNCTION app.strict_word_similarity(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$strict_word_similarity$function$;

CREATE FUNCTION app.strict_word_similarity_commutator_op(text, text) RETURNS boolean
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$strict_word_similarity_commutator_op$function$;

CREATE FUNCTION app.strict_word_similarity_dist_commutator_op(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$strict_word_similarity_dist_commutator_op$function$;

CREATE FUNCTION app.strict_word_similarity_dist_op(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$strict_word_similarity_dist_op$function$;

CREATE FUNCTION app.strict_word_similarity_op(text, text) RETURNS boolean
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$strict_word_similarity_op$function$;

CREATE FUNCTION app.svals(app.hstore) RETURNS SETOF text
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/hstore', $function$hstore_svals$function$;

CREATE FUNCTION app.takes(a app.tiny_state, b app.tiny_amount, c app.tiny_pair, d app.tiny_table, e app.hstore, f app.tiny_view) RETURNS app.tiny_amount
 LANGUAGE sql
AS $function$SELECT b$function$;

CREATE FUNCTION app.tconvert(text, text) RETURNS app.hstore
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE
AS '$libdir/hstore', $function$hstore_from_text$function$;

CREATE FUNCTION app.tiny_as_table() RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

-- @overload 1
CREATE FUNCTION app.tiny_call(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.tiny_call(integer) IS 'of the extension';

-- @overload 2
CREATE FUNCTION app.tiny_call(a text) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.tiny_note() RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;
COMMENT ON FUNCTION app.tiny_note() IS 'of the extension';

-- @overload 2
CREATE FUNCTION app.tiny_rows(z date) RETURNS SETOF date
 LANGUAGE sql
AS $function$SELECT z$function$;

-- @overload 1
-- @table
CREATE FUNCTION app.tiny_rows(a integer) RETURNS SETOF integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

-- @overload 3
CREATE FUNCTION app.tiny_rows(zz text) RETURNS SETOF text
 LANGUAGE sql
AS $function$SELECT zz$function$;

-- @returns integer
CREATE AGGREGATE app.tiny_total(integer) (SFUNC = pg_catalog.int4pl, STYPE = integer);

-- @overload 1
CREATE FUNCTION app.tiny_touch() RETURNS trigger
 LANGUAGE plpgsql
AS $function$BEGIN RETURN NEW; END$function$;

-- @overload 2
CREATE FUNCTION app.tiny_touch(a integer) RETURNS integer
 LANGUAGE sql
AS $function$SELECT 1$function$;

CREATE FUNCTION app.word_similarity(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$word_similarity$function$;

CREATE FUNCTION app.word_similarity_commutator_op(text, text) RETURNS boolean
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$word_similarity_commutator_op$function$;

CREATE FUNCTION app.word_similarity_dist_commutator_op(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$word_similarity_dist_commutator_op$function$;

CREATE FUNCTION app.word_similarity_dist_op(text, text) RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$word_similarity_dist_op$function$;

CREATE FUNCTION app.word_similarity_op(text, text) RETURNS boolean
 LANGUAGE c
 STABLE PARALLEL SAFE STRICT
AS '$libdir/pg_trgm', $function$word_similarity_op$function$;

CREATE PROCEDURE app.tiny_run()
 LANGUAGE sql
AS $procedure$SELECT 1$procedure$;

-- @column id integer
-- @column owner integer
-- @column state app.tiny_state
-- @column states app.tiny_state[]
-- @column amount app.tiny_amount
-- @column over app.tiny_over
-- @column list app.tiny_list
-- @column amounts app.tiny_amount[]
-- @column pair app.tiny_pair
-- @column pairs app.tiny_pair[]
-- @column span app.tiny_span
-- @column attrs app.hstore
-- @column email elsewhere.citext
-- @column emails elsewhere.citext[]
-- @column entry app.tiny_table
-- @column n integer
-- @column name text
-- @column s real
CREATE VIEW app.of_uses AS
 SELECT id,
    owner,
    state,
    states,
    amount,
    over,
    list,
    amounts,
    pair,
    pairs,
    span,
    attrs,
    email,
    emails,
    entry,
    n,
    name,
    app.similarity(name, 'x'::text) AS s
   FROM app.uses;

-- @column id integer
-- @column amount app.tiny_amount
CREATE VIEW app.tiny_view AS
 SELECT id,
    amount
   FROM app.tiny_table;

-- @column id integer
-- @column owner integer
-- @column state app.tiny_state
-- @column states app.tiny_state[]
-- @column amount app.tiny_amount
-- @column over app.tiny_over
-- @column list app.tiny_list
-- @column amounts app.tiny_amount[]
-- @column pair app.tiny_pair
-- @column pairs app.tiny_pair[]
-- @column span app.tiny_span
-- @column attrs app.hstore
-- @column email elsewhere.citext
-- @column emails elsewhere.citext[]
-- @column entry app.tiny_table
-- @column n integer
-- @column name text
CREATE MATERIALIZED VIEW app.stored_uses AS
 SELECT id,
    owner,
    state,
    states,
    amount,
    over,
    list,
    amounts,
    pair,
    pairs,
    span,
    attrs,
    email,
    emails,
    entry,
    n,
    name
   FROM app.uses;

-- @column id integer
-- @column amount app.tiny_amount
CREATE MATERIALIZED VIEW app.tiny_stored AS
 SELECT id,
    amount
   FROM app.tiny_table;

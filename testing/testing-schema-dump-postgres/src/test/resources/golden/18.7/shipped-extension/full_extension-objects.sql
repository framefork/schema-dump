CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.account (
  id bigint NOT NULL,
  email app.citext NOT NULL,
  CONSTRAINT account_pkey PRIMARY KEY (id),
  CONSTRAINT account_email_key UNIQUE (email)
);
CREATE INDEX account_email_trgm ON app.account USING gin (((email)::text) app.gin_trgm_ops);

-- @overload 2
CREATE FUNCTION app.citext(boolean) RETURNS app.citext
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$booltext$function$;

-- @overload 1
CREATE FUNCTION app.citext(character) RETURNS app.citext
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$rtrim1$function$;

-- @overload 3
CREATE FUNCTION app.citext(inet) RETURNS app.citext
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$network_show$function$;

CREATE FUNCTION app.citext_cmp(app.citext, app.citext) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_cmp$function$;

CREATE FUNCTION app.citext_eq(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_eq$function$;

CREATE FUNCTION app.citext_ge(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_ge$function$;

CREATE FUNCTION app.citext_gt(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_gt$function$;

CREATE FUNCTION app.citext_hash(app.citext) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_hash$function$;

CREATE FUNCTION app.citext_hash_extended(app.citext, bigint) RETURNS bigint
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_hash_extended$function$;

CREATE FUNCTION app.citext_larger(app.citext, app.citext) RETURNS app.citext
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_larger$function$;

CREATE FUNCTION app.citext_le(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_le$function$;

CREATE FUNCTION app.citext_lt(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_lt$function$;

CREATE FUNCTION app.citext_ne(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_ne$function$;

CREATE FUNCTION app.citext_pattern_cmp(app.citext, app.citext) RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_pattern_cmp$function$;

CREATE FUNCTION app.citext_pattern_ge(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_pattern_ge$function$;

CREATE FUNCTION app.citext_pattern_gt(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_pattern_gt$function$;

CREATE FUNCTION app.citext_pattern_le(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_pattern_le$function$;

CREATE FUNCTION app.citext_pattern_lt(app.citext, app.citext) RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_pattern_lt$function$;

CREATE FUNCTION app.citext_smaller(app.citext, app.citext) RETURNS app.citext
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/citext', $function$citext_smaller$function$;

CREATE FUNCTION app.citextin(cstring) RETURNS app.citext
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$textin$function$;

CREATE FUNCTION app.citextout(app.citext) RETURNS cstring
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$textout$function$;

CREATE FUNCTION app.citextrecv(internal) RETURNS app.citext
 LANGUAGE internal
 STABLE PARALLEL SAFE STRICT
AS $function$textrecv$function$;

CREATE FUNCTION app.citextsend(app.citext) RETURNS bytea
 LANGUAGE internal
 STABLE PARALLEL SAFE STRICT
AS $function$textsend$function$;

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

-- @returns app.citext
CREATE AGGREGATE app.max(app.citext) (SFUNC = app.citext_larger, STYPE = app.citext);

-- @returns app.citext
CREATE AGGREGATE app.min(app.citext) (SFUNC = app.citext_smaller, STYPE = app.citext);

-- @overload 1
CREATE FUNCTION app.regexp_match(string app.citext, pattern app.citext) RETURNS text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_match((string)::text, (pattern)::text, 'i'::text)
/*$body$*/;

-- @overload 2
CREATE FUNCTION app.regexp_match(string app.citext, pattern app.citext, flags text) RETURNS text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_match((string)::text, (pattern)::text, CASE WHEN (strpos(flags, 'c'::text) = 0) THEN (flags || 'i'::text) ELSE flags END)
/*$body$*/;

-- @overload 1
-- @table
CREATE FUNCTION app.regexp_matches(string app.citext, pattern app.citext) RETURNS SETOF text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT ROWS 1
/*$body$*/
RETURN regexp_matches((string)::text, (pattern)::text, 'i'::text)
/*$body$*/;

-- @overload 2
CREATE FUNCTION app.regexp_matches(string app.citext, pattern app.citext, flags text) RETURNS SETOF text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT ROWS 10
/*$body$*/
RETURN regexp_matches((string)::text, (pattern)::text, CASE WHEN (strpos(flags, 'c'::text) = 0) THEN (flags || 'i'::text) ELSE flags END)
/*$body$*/;

-- @overload 1
CREATE FUNCTION app.regexp_replace(string app.citext, pattern app.citext, replacement text) RETURNS text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_replace((string)::text, (pattern)::text, replacement, 'i'::text)
/*$body$*/;

-- @overload 2
CREATE FUNCTION app.regexp_replace(string app.citext, pattern app.citext, replacement text, flags text) RETURNS text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_replace((string)::text, (pattern)::text, replacement, CASE WHEN (strpos(flags, 'c'::text) = 0) THEN (flags || 'i'::text) ELSE flags END)
/*$body$*/;

-- @overload 1
CREATE FUNCTION app.regexp_split_to_array(string app.citext, pattern app.citext) RETURNS text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_split_to_array((string)::text, (pattern)::text, 'i'::text)
/*$body$*/;

-- @overload 2
CREATE FUNCTION app.regexp_split_to_array(string app.citext, pattern app.citext, flags text) RETURNS text[]
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_split_to_array((string)::text, (pattern)::text, CASE WHEN (strpos(flags, 'c'::text) = 0) THEN (flags || 'i'::text) ELSE flags END)
/*$body$*/;

-- @overload 1
-- @table
CREATE FUNCTION app.regexp_split_to_table(string app.citext, pattern app.citext) RETURNS SETOF text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_split_to_table((string)::text, (pattern)::text, 'i'::text)
/*$body$*/;

-- @overload 2
CREATE FUNCTION app.regexp_split_to_table(string app.citext, pattern app.citext, flags text) RETURNS SETOF text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_split_to_table((string)::text, (pattern)::text, CASE WHEN (strpos(flags, 'c'::text) = 0) THEN (flags || 'i'::text) ELSE flags END)
/*$body$*/;

CREATE FUNCTION app.replace(app.citext, app.citext, app.citext) RETURNS text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN regexp_replace(($1)::text, regexp_replace(($2)::text, '([^a-zA-Z_0-9])'::text, '\\\1'::text, 'g'::text), ($3)::text, 'gi'::text)
/*$body$*/;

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

CREATE FUNCTION app.split_part(app.citext, app.citext, integer) RETURNS text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN (regexp_split_to_array(($1)::text, regexp_replace(($2)::text, '([^a-zA-Z_0-9])'::text, '\\\1'::text, 'g'::text), 'i'::text))[$3]
/*$body$*/;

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

CREATE FUNCTION app.strpos(app.citext, app.citext) RETURNS integer
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN strpos(lower(($1)::text), lower(($2)::text))
/*$body$*/;

-- @overload 1
CREATE FUNCTION app.texticlike(app.citext, app.citext) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticlike$function$;

-- @overload 2
CREATE FUNCTION app.texticlike(app.citext, text) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticlike$function$;

-- @overload 1
CREATE FUNCTION app.texticnlike(app.citext, app.citext) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticnlike$function$;

-- @overload 2
CREATE FUNCTION app.texticnlike(app.citext, text) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticnlike$function$;

-- @overload 1
CREATE FUNCTION app.texticregexeq(app.citext, app.citext) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticregexeq$function$;

-- @overload 2
CREATE FUNCTION app.texticregexeq(app.citext, text) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticregexeq$function$;

-- @overload 1
CREATE FUNCTION app.texticregexne(app.citext, app.citext) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticregexne$function$;

-- @overload 2
CREATE FUNCTION app.texticregexne(app.citext, text) RETURNS boolean
 LANGUAGE internal
 IMMUTABLE PARALLEL SAFE STRICT
AS $function$texticregexne$function$;

CREATE FUNCTION app.translate(app.citext, app.citext, text) RETURNS text
 LANGUAGE sql
 IMMUTABLE PARALLEL SAFE STRICT
/*$body$*/
RETURN translate(translate(($1)::text, lower(($2)::text), $3), upper(($2)::text), $3)
/*$body$*/;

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

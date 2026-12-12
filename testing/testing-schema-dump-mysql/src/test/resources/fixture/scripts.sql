-- Routines that only MySQL 9 has: one written in JavaScript and one of vectors. It runs as root, one statement at a time, on the 9.7 image only.

CREATE DATABASE `scripts`;

CREATE FUNCTION `scripts`.`twice`(a INT) RETURNS INT LANGUAGE JAVASCRIPT DETERMINISTIC AS $$ return a * 2; $$;

CREATE FUNCTION `scripts`.`embedding`(v VECTOR(5)) RETURNS VECTOR(3) NO SQL RETURN NULL;

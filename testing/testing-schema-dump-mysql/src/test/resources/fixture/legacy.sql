-- A database whose default character set differs from the fixture schema's, so a routine of it names its character sets in a dump of both. It runs as
-- root, one statement at a time.

CREATE DATABASE `legacy` CHARACTER SET latin1;

CREATE FUNCTION `legacy`.`upper_name`(name varchar(20) CHARACTER SET latin1) RETURNS varchar(20) CHARACTER SET latin1 NO SQL RETURN upper(name);

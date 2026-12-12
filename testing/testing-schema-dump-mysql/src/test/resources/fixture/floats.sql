-- Floating point columns that an expression created, in a database of their own. It runs as root, one statement at a time, after the fixture schema.

CREATE DATABASE `floats`;

CREATE TABLE `floats`.`copied` AS SELECT sum(`depth`) AS `a`, ifnull(max(`depth`), 1) AS `b`, 1e3 AS `c`, sum(`height`) AS `d`, max(`width`) AS `e` FROM `app`.`sites`;

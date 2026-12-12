-- A table and a view over it. The golden test also loads mysqldump's output of this database into the databases reloaded and
-- reloaded_without_sql_mode, the second time without the SQL mode mysqldump sets for the view. It runs as root, one statement at a time.

CREATE DATABASE `original`;

CREATE TABLE `original`.`a` (`id` int NOT NULL, `email` varchar(255) NOT NULL, PRIMARY KEY (`id`));

CREATE VIEW `original`.`v` AS SELECT `id`, upper(`email`) AS `email_upper` FROM `original`.`a`;

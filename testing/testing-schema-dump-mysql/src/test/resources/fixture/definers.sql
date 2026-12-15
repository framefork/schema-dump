-- Explicit definers on a view, a routine, a trigger and an event; two triggers that fire in another order than their names; a trigger, a function and an
-- event created in the SQL mode NO_BACKSLASH_ESCAPES, and an event created in its own time zone. It runs as root, one statement at a time.

CREATE USER 'schema_dump_definer'@'localhost';

CREATE DATABASE `definers`;

CREATE TABLE `definers`.`items` (`id` int NOT NULL PRIMARY KEY, `note` varchar(50) DEFAULT NULL);

CREATE DEFINER = 'schema_dump_definer'@'localhost' SQL SECURITY DEFINER VIEW `definers`.`notes` AS SELECT `id`, `note` FROM `definers`.`items`;

CREATE DEFINER = 'schema_dump_definer'@'localhost' FUNCTION `definers`.`shout`(`x` varchar(50)) RETURNS varchar(60) DETERMINISTIC RETURN concat(upper(x), '!');

CREATE DEFINER = 'schema_dump_definer'@'localhost' TRIGGER `definers`.`z_first` BEFORE INSERT ON `definers`.`items` FOR EACH ROW SET NEW.note = coalesce(NEW.note, 'a');

CREATE TRIGGER `definers`.`a_second` BEFORE INSERT ON `definers`.`items` FOR EACH ROW FOLLOWS `z_first` SET NEW.note = concat(NEW.note, 'b');

SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES';

CREATE TRIGGER `definers`.`items_bu` BEFORE UPDATE ON `definers`.`items` FOR EACH ROW BEGIN SET NEW.note = concat(NEW.note, '\'); END;

-- A backslash in the values of a routine's types and in an event's comment, which the catalog prints with backslash escapes.
CREATE FUNCTION `definers`.`pick`(`x` enum('a\b','c')) RETURNS set('d\e','f') DETERMINISTIC RETURN 'f';

CREATE EVENT `definers`.`backslashed` ON SCHEDULE AT '2030-01-01 00:00:00' ON COMPLETION PRESERVE DISABLE COMMENT 'c \ d' DO SELECT 1;

SET SESSION sql_mode = DEFAULT;

SET SESSION time_zone = '+02:00';

CREATE DEFINER = 'schema_dump_definer'@'localhost' EVENT `definers`.`nightly` ON SCHEDULE EVERY 1 DAY STARTS '2030-01-01 03:00:00' ON COMPLETION PRESERVE DISABLE
  COMMENT 'runs at night' DO UPDATE `definers`.`items` SET `note` = 'n;';

SET SESSION time_zone = SYSTEM;

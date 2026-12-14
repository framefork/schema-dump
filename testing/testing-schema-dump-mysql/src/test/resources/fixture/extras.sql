-- A trigger, an event and a view WITH CHECK OPTION, as mysqldump's tests of the fixture schema have them, in a database of their own, so the dumps of
-- the fixture schema stay as they are. The event starts at a fixed time, so its schedule does not depend on when the fixture loads. It runs as root, one
-- statement at a time.

CREATE DATABASE `extras`;

CREATE TABLE `extras`.`orders` LIKE `app`.`orders`;

CREATE TRIGGER `extras`.`orders_bi` BEFORE INSERT ON `extras`.`orders` FOR EACH ROW BEGIN SET NEW.note = coalesce(NEW.note, 'n;a'); SET NEW.express = 0; END;

CREATE EVENT `extras`.`purge` ON SCHEDULE EVERY 1 DAY STARTS '2030-01-01 00:00:00' DO BEGIN UPDATE `extras`.`orders` SET note = 'a;'; END;

CREATE VIEW `extras`.`expensive` AS SELECT `id`, `total` FROM `app`.`order_items` WHERE `total` > 10 WITH CHECK OPTION;

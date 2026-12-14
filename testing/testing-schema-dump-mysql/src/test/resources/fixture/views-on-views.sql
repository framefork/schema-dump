-- Views that read other views, whose names sort before the views they read, and a view WITH LOCAL CHECK OPTION, in a database of its own. It runs as
-- root, one statement at a time.

CREATE DATABASE `views_on_views`;

CREATE TABLE `views_on_views`.`items` (`id` int NOT NULL PRIMARY KEY, `price` decimal(10,2) NOT NULL);

CREATE VIEW `views_on_views`.`z_base` AS SELECT `id`, `price` FROM `views_on_views`.`items`;

CREATE VIEW `views_on_views`.`a_expensive` AS SELECT `id`, `price` FROM `views_on_views`.`z_base` WHERE `price` > 10 WITH LOCAL CHECK OPTION;

CREATE VIEW `views_on_views`.`m_top` AS SELECT `id` FROM `views_on_views`.`a_expensive` ORDER BY `price` DESC LIMIT 3;

-- Zero dates as column defaults, which only a lax SQL mode creates, in a database of its own. It runs as root, one statement at a time.

CREATE DATABASE `zero_dates`;

SET SESSION sql_mode = 'NO_ENGINE_SUBSTITUTION';

CREATE TABLE `zero_dates`.`happenings` (
  `id` int NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `happened_at` datetime NOT NULL DEFAULT '0000-00-00 00:00:00',
  `day` date NOT NULL DEFAULT '0000-00-00',
  `seen_at` timestamp NOT NULL DEFAULT '0000-00-00 00:00:00'
);

SET SESSION sql_mode = DEFAULT;

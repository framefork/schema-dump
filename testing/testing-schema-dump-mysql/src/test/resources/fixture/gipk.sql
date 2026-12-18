-- A table with a primary key that MySQL generates, my_row_id, with a unique key, an index, a foreign key and rows, so it has an AUTO_INCREMENT counter;
-- and the table it references, whose own statement creates an invisible primary key column, which is no generated key. The unique key has a nullable
-- column: MySQL 9.7 generates no key for a table that has a unique key on columns that are all NOT NULL.
CREATE DATABASE `gipk`;
CREATE TABLE `gipk`.`sensors` (
    `id` bigint unsigned NOT NULL AUTO_INCREMENT INVISIBLE,
    `name` varchar(20) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `sensors_name` (`name`)
);
SET SESSION sql_generate_invisible_primary_key = ON;
CREATE TABLE `gipk`.`readings` (
    `sensor` varchar(20) NOT NULL,
    `taken_at` datetime DEFAULT NULL,
    `value` decimal(10,2) DEFAULT NULL,
    UNIQUE KEY `readings_sensor_taken_at` (`sensor`, `taken_at`),
    KEY `readings_taken_at` (`taken_at`),
    CONSTRAINT `readings_sensor` FOREIGN KEY (`sensor`) REFERENCES `gipk`.`sensors` (`name`)
);
SET SESSION sql_generate_invisible_primary_key = OFF;
INSERT INTO `gipk`.`sensors` (`name`) VALUES ('north'), ('south');
INSERT INTO `gipk`.`readings` (`sensor`, `taken_at`, `value`) VALUES ('north', '2026-01-01 00:00:00', 1.50), ('south', '2026-01-01 00:00:00', 2.25);

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `floats` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `floats` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `floats`.`copied` (
  `a` double DEFAULT NULL,
  `b` float NOT NULL DEFAULT '0',
  `c` double NOT NULL DEFAULT '0',
  `d` double(19,2) DEFAULT NULL,
  `e` float(7,4) DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

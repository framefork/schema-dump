SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `reloaded_without_sql_mode` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `reloaded_without_sql_mode` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `reloaded_without_sql_mode`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

USE `reloaded_without_sql_mode`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `reloaded_without_sql_mode`.`v` AS select `reloaded_without_sql_mode`.`a`.`id` AS `id`,upper(`reloaded_without_sql_mode`.`a`.`email`) AS `email_upper` from `reloaded_without_sql_mode`.`a`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

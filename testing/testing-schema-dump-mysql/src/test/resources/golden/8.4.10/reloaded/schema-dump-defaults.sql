SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `reloaded` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `reloaded` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `reloaded`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

USE `reloaded`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `reloaded`.`v` AS select `reloaded`.`a`.`id` AS `id`,upper(`reloaded`.`a`.`email`) AS `email_upper` from `reloaded`.`a`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

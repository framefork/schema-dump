CREATE TABLE `reloaded_without_sql_mode`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- @column `id` int NOT NULL
-- @column `email_upper` varchar(255) DEFAULT NULL
CREATE VIEW `reloaded_without_sql_mode`.`v` AS select NULL AS `id`, NULL AS `email_upper` from DUAL where false;

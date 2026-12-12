CREATE TABLE `reloaded_without_sql_mode`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `reloaded_without_sql_mode`.`v` AS select `reloaded_without_sql_mode`.`a`.`id` AS `id`,upper(`reloaded_without_sql_mode`.`a`.`email`) AS `email_upper` from `reloaded_without_sql_mode`.`a`;

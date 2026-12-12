CREATE TABLE `reloaded`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `reloaded`.`v` AS select `reloaded`.`a`.`id` AS `id`,upper(`reloaded`.`a`.`email`) AS `email_upper` from `reloaded`.`a`;

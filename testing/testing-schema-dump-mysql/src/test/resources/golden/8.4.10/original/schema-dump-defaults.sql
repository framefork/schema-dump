CREATE TABLE `original`.`a` (
  `id` int NOT NULL,
  `email` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `original`.`v` AS select `original`.`a`.`id` AS `id`,upper(`original`.`a`.`email`) AS `email_upper` from `original`.`a`;

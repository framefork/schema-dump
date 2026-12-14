SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `views_on_views` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `views_on_views` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `views_on_views`.`items` (
  `id` int NOT NULL,
  `price` decimal(10,2) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

USE `views_on_views`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `views_on_views`.`z_base` AS select `views_on_views`.`items`.`id` AS `id`,`views_on_views`.`items`.`price` AS `price` from `views_on_views`.`items`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `views_on_views`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `views_on_views`.`a_expensive` AS select `views_on_views`.`z_base`.`id` AS `id`,`views_on_views`.`z_base`.`price` AS `price` from `views_on_views`.`z_base` where (`views_on_views`.`z_base`.`price` > 10) WITH LOCAL CHECK OPTION;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `views_on_views`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `views_on_views`.`m_top` AS select `views_on_views`.`a_expensive`.`id` AS `id` from `views_on_views`.`a_expensive` order by `views_on_views`.`a_expensive`.`price` desc limit 3;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

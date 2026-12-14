SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `definers` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `definers` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `definers`.`items` (
  `id` int NOT NULL,
  `note` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `definers`.`pick`(
  `x` enum('a\b','c')
) RETURNS set('d\e','f')
    DETERMINISTIC
RETURN 'f'
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` FUNCTION `definers`.`shout`(
  `x` varchar(50)
) RETURNS varchar(60)
    DETERMINISTIC
RETURN concat(upper(x), '!')
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `definers`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`schema_dump_definer`@`localhost` SQL SECURITY DEFINER VIEW `definers`.`notes` AS select `definers`.`items`.`id` AS `id`,`definers`.`items`.`note` AS `note` from `definers`.`items`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES';
DELIMITER ;;
CREATE DEFINER=`root`@`%` TRIGGER `definers`.`items_bu` BEFORE UPDATE ON `definers`.`items` FOR EACH ROW BEGIN SET NEW.note = concat(NEW.note, '\'); END
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` TRIGGER `definers`.`z_first` BEFORE INSERT ON `definers`.`items` FOR EACH ROW SET NEW.note = coalesce(NEW.note, 'a')
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` TRIGGER `definers`.`a_second` BEFORE INSERT ON `definers`.`items` FOR EACH ROW SET NEW.note = concat(NEW.note, 'b')
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES';
SET @saved_time_zone = @@SESSION.time_zone;
SET SESSION time_zone = 'SYSTEM';
DELIMITER ;;
CREATE DEFINER=`root`@`%` EVENT `definers`.`backslashed` ON SCHEDULE AT '2030-01-01 00:00:00' ON COMPLETION PRESERVE DISABLE COMMENT 'c \ d' DO SELECT 1
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;
SET SESSION time_zone = @saved_time_zone;

USE `definers`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET @saved_time_zone = @@SESSION.time_zone;
SET SESSION time_zone = '+02:00';
DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` EVENT `definers`.`nightly` ON SCHEDULE EVERY 1 DAY STARTS '2030-01-01 03:00:00' ON COMPLETION PRESERVE DISABLE COMMENT 'runs at night' DO UPDATE `definers`.`items` SET `note` = 'n;'
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;
SET SESSION time_zone = @saved_time_zone;

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

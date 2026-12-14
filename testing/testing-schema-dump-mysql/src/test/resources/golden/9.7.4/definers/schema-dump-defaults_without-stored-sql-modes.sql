CREATE TABLE `definers`.`items` (
  `id` int NOT NULL,
  `note` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `definers`.`pick`(
  `x` enum('a\\b','c')
) RETURNS set('d\\e','f')
    DETERMINISTIC
RETURN 'f'
;;
DELIMITER ;

DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` FUNCTION `definers`.`shout`(
  `x` varchar(50)
) RETURNS varchar(60)
    DETERMINISTIC
RETURN concat(upper(x), '!')
;;
DELIMITER ;

CREATE ALGORITHM=UNDEFINED DEFINER=`schema_dump_definer`@`localhost` SQL SECURITY DEFINER VIEW `definers`.`notes` AS select `definers`.`items`.`id` AS `id`,`definers`.`items`.`note` AS `note` from `definers`.`items`;

DELIMITER ;;
CREATE DEFINER=`root`@`%` TRIGGER `definers`.`items_bu` BEFORE UPDATE ON `definers`.`items` FOR EACH ROW BEGIN SET NEW.note = concat(NEW.note, '\'); END
;;
DELIMITER ;

DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` TRIGGER `definers`.`z_first` BEFORE INSERT ON `definers`.`items` FOR EACH ROW SET NEW.note = coalesce(NEW.note, 'a')
;;
DELIMITER ;

DELIMITER ;;
CREATE DEFINER=`root`@`%` TRIGGER `definers`.`a_second` BEFORE INSERT ON `definers`.`items` FOR EACH ROW SET NEW.note = concat(NEW.note, 'b')
;;
DELIMITER ;

DELIMITER ;;
CREATE DEFINER=`root`@`%` EVENT `definers`.`backslashed` ON SCHEDULE AT '2030-01-01 00:00:00' ON COMPLETION PRESERVE DISABLE COMMENT 'c \\ d' DO SELECT 1
;;
DELIMITER ;

DELIMITER ;;
CREATE DEFINER=`schema_dump_definer`@`localhost` EVENT `definers`.`nightly` ON SCHEDULE EVERY 1 DAY STARTS '2030-01-01 03:00:00' ON COMPLETION PRESERVE DISABLE COMMENT 'runs at night' DO UPDATE `definers`.`items` SET `note` = 'n;'
;;
DELIMITER ;

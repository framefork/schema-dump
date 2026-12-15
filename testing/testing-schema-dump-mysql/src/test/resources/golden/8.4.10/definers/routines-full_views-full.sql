CREATE TABLE `definers`.`items` (
  `id` int NOT NULL,
  `note` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

DELIMITER ;;
CREATE FUNCTION `definers`.`pick`(
  `x` enum('a\\b','c')
) RETURNS set('d\\e','f')
    DETERMINISTIC
RETURN 'f'
;;
DELIMITER ;

DELIMITER ;;
CREATE FUNCTION `definers`.`shout`(
  `x` varchar(50)
) RETURNS varchar(60)
    DETERMINISTIC
RETURN concat(upper(x), '!')
;;
DELIMITER ;

-- @column `id` int NOT NULL
-- @column `note` varchar(50) DEFAULT NULL
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `definers`.`notes` AS select `definers`.`items`.`id` AS `id`,`definers`.`items`.`note` AS `note` from `definers`.`items`;

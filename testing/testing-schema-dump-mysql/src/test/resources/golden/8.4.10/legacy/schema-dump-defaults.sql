SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `legacy` DEFAULT CHARACTER SET latin1 COLLATE latin1_swedish_ci;
ALTER DATABASE `legacy` DEFAULT CHARACTER SET latin1 COLLATE latin1_swedish_ci;

USE `legacy`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `legacy`.`upper_name`(
  `name` varchar(20)
) RETURNS varchar(20)
    NO SQL
RETURN upper(name)
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

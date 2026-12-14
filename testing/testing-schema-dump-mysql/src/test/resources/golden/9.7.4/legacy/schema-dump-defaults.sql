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

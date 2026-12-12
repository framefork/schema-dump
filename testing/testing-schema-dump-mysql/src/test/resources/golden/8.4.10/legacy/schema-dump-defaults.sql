DELIMITER ;;
CREATE FUNCTION `legacy`.`upper_name`(
  `name` varchar(20)
) RETURNS varchar(20)
    NO SQL
RETURN upper(name)
;;
DELIMITER ;

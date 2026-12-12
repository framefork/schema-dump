CREATE TABLE `app_reporting`.`daily_sales` (
  `day` date NOT NULL,
  `amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `orders` smallint unsigned NOT NULL DEFAULT '0',
  `best_customer` bigint unsigned DEFAULT NULL,
  PRIMARY KEY (`day`),
  KEY `daily_sales_customer` (`best_customer`),
  CONSTRAINT `daily_sales_customer` FOREIGN KEY (`best_customer`) REFERENCES `app`.`customers` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `app_reporting`.`notes` (
  `my_row_id` bigint unsigned NOT NULL AUTO_INCREMENT /*!80023 INVISIBLE */,
  `note` varchar(100) NOT NULL,
  `text` mediumtext,
  `plain` text CHARACTER SET latin1 COLLATE latin1_swedish_ci,
  PRIMARY KEY (`my_row_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf16;

CREATE FUNCTION `app_reporting`.`day_label`(
  `day` date
) RETURNS char(10)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app_reporting`.`day_labels`() RETURNS int
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE PROCEDURE `app_reporting`.`recalculate`(
  IN `day` date
)
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

-- @column `day` date NOT NULL
-- @column `orders` smallint unsigned NOT NULL DEFAULT '0'
CREATE VIEW `app_reporting`.`busy_days` AS select NULL AS `day`, NULL AS `orders` from DUAL where false;

-- @column `label` varchar(10) DEFAULT NULL
CREATE VIEW `app_reporting`.`labelled_days` AS select NULL AS `label` from DUAL where false;

-- @column `month` int DEFAULT NULL
-- @column `amount` decimal(36,2) DEFAULT NULL
CREATE VIEW `app_reporting`.`monthly_sales` AS select NULL AS `month`, NULL AS `amount` from DUAL where false;

-- @column `days` bigint NOT NULL DEFAULT '0'
-- @column `amount` decimal(36,2) DEFAULT NULL
CREATE VIEW `app_reporting`.`sales_totals` AS select NULL AS `days`, NULL AS `amount` from DUAL where false;

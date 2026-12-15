SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `app` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `app` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS `app_reporting` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `app_reporting` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `app`.`customers` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `email` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT 'the login',
  `credit` decimal(10,2) unsigned NOT NULL DEFAULT '0.00' COMMENT 'no AUTO_INCREMENT=5 here',
  `rating` double DEFAULT NULL,
  `flags` bit(3) NOT NULL DEFAULT b'0',
  `preferences` json DEFAULT (json_object(_utf8mb4'newsletter',false)),
  `born_on` date DEFAULT NULL,
  `bio` mediumtext,
  PRIMARY KEY (`id`),
  UNIQUE KEY `customers_email` (`email`),
  UNIQUE KEY `customers_email_lower` ((lower(`email`)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `app`.`events` (
  `seq` bigint unsigned NOT NULL AUTO_INCREMENT /*!80023 INVISIBLE */,
  `name` varchar(50) NOT NULL DEFAULT '/*!80000 x */' COMMENT 'it''s /*!80023 INVISIBLE */ or \\'' not',
  `marks` bit(3) DEFAULT b'101',
  `open` bit(1) NOT NULL DEFAULT b'1',
  `name_length` int GENERATED ALWAYS AS (char_length(`name`)) STORED /*!80023 INVISIBLE */,
  `name_lower` varchar(50) GENERATED ALWAYS AS (lower(`name`)) VIRTUAL /*!80023 INVISIBLE */,
  `name_digits` int GENERATED ALWAYS AS (regexp_like(`name`,_utf8mb4'^\\d+\'$')) VIRTUAL,
  `path` varchar(20) DEFAULT (replace(_utf8mb4'a\\b',_utf8mb4'b',_utf8mb4'\n')),
  PRIMARY KEY (`seq`),
  CONSTRAINT `events_name_digits` CHECK (regexp_like(`name`,_utf8mb4'^\\D*\'?$'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `app`.`flyway_schema_history` (
  `installed_rank` int NOT NULL NOT SECONDARY AUTO_INCREMENT,
  `version` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`installed_rank`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `app`.`order_items` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `sku` char(12) NOT NULL COMMENT 'stock keeping unit ',
  `quantity` int unsigned NOT NULL,
  `unit_price` decimal(12,2) NOT NULL,
  `total` decimal(14,2) GENERATED ALWAYS AS ((`quantity` * `unit_price`)) STORED,
  `sold_on` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `order_items_order` (`order_id`),
  KEY `order_items_day` (`sold_on`),
  CONSTRAINT `order_items_day` FOREIGN KEY (`sold_on`) REFERENCES `app_reporting`.`daily_sales` (`day`),
  CONSTRAINT `order_items_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
  CONSTRAINT `order_items_quantity_positive` CHECK ((`quantity` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT=' one row per order line ';

CREATE TABLE `app`.`orders` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `customer_id` bigint unsigned NOT NULL,
  `status` enum('NEW','PAID','SHIPPED','CANCELLED') NOT NULL DEFAULT 'NEW' COMMENT 'how far the order''s delivery is ',
  `express` tinyint(1) NOT NULL DEFAULT '0',
  `note` varchar(200) DEFAULT NULL COMMENT ' free text, it''s optional',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` timestamp(3) NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `orders_status_created` (`status`,`created_at` DESC),
  KEY `orders_note_prefix` (`note`(20)) COMMENT 'for prefix searches',
  KEY `orders_customer` (`customer_id`),
  KEY `orders_note_lower` ((lower(`note`))),
  CONSTRAINT `orders_customer` FOREIGN KEY (`customer_id`) REFERENCES `customers` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='one row per order';

CREATE TABLE `app`.`sites` (
  `id` int NOT NULL,
  `kind` enum('WAREHOUSE','it''s','a,b') DEFAULT NULL,
  `features` set('PARKING','it''s','24/7') NOT NULL DEFAULT 'PARKING,24/7' COMMENT 'what it has',
  `memo` text CHARACTER SET utf16 COLLATE utf16_general_ci,
  `essay` longtext CHARACTER SET utf32 COLLATE utf32_general_ci,
  `label` tinytext CHARACTER SET ucs2 COLLATE ucs2_bin,
  `opened` year NOT NULL DEFAULT '2020',
  `closed` year DEFAULT NULL,
  `code` tinytext CHARACTER SET latin1 COLLATE latin1_swedish_ci,
  `icon` tinyblob,
  `photo` blob DEFAULT (_utf8mb4'x'),
  `plan` mediumblob NOT NULL,
  `scan` longblob,
  `anywhere` geometry DEFAULT NULL,
  `position` point NOT NULL /*!80003 SRID 4326 */,
  `fence` linestring DEFAULT NULL COMMENT 'around	\r\nit\r',
  `area` polygon DEFAULT NULL,
  `gates` multipoint DEFAULT NULL,
  `roads` multilinestring DEFAULT NULL,
  `areas` multipolygon DEFAULT NULL,
  `everything` geomcollection DEFAULT NULL,
  `width` float(7,4) DEFAULT NULL,
  `height` double(10,2) unsigned DEFAULT NULL,
  `depth` float unsigned DEFAULT NULL,
  `digest` binary(4) NOT NULL DEFAULT 'ab\0\0',
  `token` varbinary(9) DEFAULT 0x00FF27,
  `mark` varbinary(9) DEFAULT 'ž\\''\n',
  `signature` varbinary(9) DEFAULT 0xFF41,
  `nothing` varbinary(3) DEFAULT '',
  `drawers` int NOT NULL /*!50606 STORAGE DISK */ /*!50606 COLUMN_FORMAT FIXED */ DEFAULT '3' /*!80021 SECONDARY_ENGINE_ATTRIBUTE '{"a": "it''s"}' */,
  `drawer_pairs` int GENERATED ALWAYS AS ((`drawers` * 2)) VIRTUAL NOT SECONDARY,
  `owner` bigint unsigned DEFAULT NULL,
  `embedding` vector(3) DEFAULT NULL,
  `any_embedding` vector(2048) NOT NULL COMMENT 'of any size',
  PRIMARY KEY (`id`),
  UNIQUE KEY `u_b` (`id`,`opened`),
  UNIQUE KEY `U_c` (`opened`,`id`),
  UNIQUE KEY `ua` (`id`,`closed`),
  UNIQUE KEY `ža` (`id`,`width`),
  KEY `i_b` (`opened`),
  KEY `I_c` (`closed`),
  KEY `ia` (`width`),
  KEY `ža2` (`height`),
  KEY `z` (`height`),
  KEY `fa` (`owner`),
  SPATIAL KEY `sites_position` (`position`),
  CONSTRAINT `f_b` FOREIGN KEY (`owner`) REFERENCES `customers` (`id`),
  CONSTRAINT `F_c` FOREIGN KEY (`owner`) REFERENCES `customers` (`id`),
  CONSTRAINT `fa` FOREIGN KEY (`owner`) REFERENCES `customers` (`id`),
  CONSTRAINT `c_b` CHECK ((`width` > 0)),
  CONSTRAINT `C_c` CHECK ((`width` > 1)),
  CONSTRAINT `ca` CHECK ((`width` > 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='a	site\r\nin  two lines\n\n';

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

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`Order_Label`(
  `order` bigint unsigned
) RETURNS varchar(20) CHARACTER SET latin1 COLLATE latin1_bin
    NO SQL
RETURN concat('#', `order`)
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`discount`(
  `rate` decimal(5,2),
  `days` int unsigned
) RETURNS decimal(12,4)
    DETERMINISTIC
RETURN rate * days
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`is_open`() RETURNS tinyint(1)
    NO SQL
RETURN TRUE
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`orderLabels`() RETURNS set('a;\nb','c')
    READS SQL DATA
    DETERMINISTIC
RETURN 'c'
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`orders`() RETURNS int
    NO SQL
RETURN 1
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`origin`() RETURNS point
    NO SQL
RETURN NULL
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`recalculate`(
  `a` int
) RETURNS int
    COMMENT 'the	function\r\n in  lines\n'
    DETERMINISTIC
RETURN a
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`seen_at`() RETURNS datetime(6)
    NO SQL
RETURN NULL
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`settings`() RETURNS json
    NO SQL
RETURN '{}'
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app`.`total_items`() RETURNS bigint unsigned
    READS SQL DATA
BEGIN RETURN (SELECT count(*) FROM `app`.`order_items`); END
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app_reporting`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app_reporting`.`day_label`(
  `day` date
) RETURNS char(10)
    NO SQL
RETURN day
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app_reporting`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` FUNCTION `app_reporting`.`day_labels`() RETURNS int
    NO SQL
RETURN 1
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`all_types`(
  IN `a_tiny` tinyint,
  IN `a_tinyu` tinyint unsigned,
  IN `a_tiny1` tinyint(1),
  IN `a_bool` tinyint(1),
  IN `a_small` smallint,
  IN `a_smallu` smallint unsigned,
  IN `a_med` mediumint,
  IN `a_medu` mediumint unsigned,
  IN `a_int` int,
  IN `a_intu` int unsigned,
  IN `a_int5` int(5) unsigned zerofill,
  IN `a_big` bigint,
  IN `a_bigu` bigint unsigned,
  IN `a_dec` decimal(10,0),
  IN `a_dec12` decimal(12,4),
  IN `a_decu` decimal(10,2) unsigned zerofill,
  IN `a_float` float,
  IN `a_float7` float(7,4),
  IN `a_dbl` double,
  IN `a_dbl10` double(10,2),
  IN `a_real` double,
  IN `a_bit` bit(1),
  IN `a_bit8` bit(8),
  IN `a_char` char(3),
  IN `a_nchar` char(3) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci,
  IN `a_vc` varchar(50),
  IN `a_vcl` varchar(20) CHARACTER SET latin1 COLLATE latin1_bin,
  IN `a_bin` binary(16),
  IN `a_vb` varbinary(30),
  IN `a_tt` tinytext,
  IN `a_text` text,
  IN `a_mt` mediumtext,
  IN `a_lt` longtext,
  IN `a_text16` text CHARACTER SET utf16 COLLATE utf16_general_ci,
  IN `a_lt32` longtext CHARACTER SET utf32 COLLATE utf32_general_ci,
  IN `a_tb` tinyblob,
  IN `a_blob` blob,
  IN `a_mb` mediumblob,
  IN `a_lb` longblob,
  IN `a_json` json,
  IN `a_enum` enum('a','b,c','it''s;\n)','č'),
  IN `a_set` set('x','yz\\'),
  IN `a_date` date,
  IN `a_dt` datetime,
  IN `a_dt6` datetime(6),
  IN `a_ts` timestamp,
  IN `a_ts3` timestamp(3),
  IN `a_time` time,
  IN `a_time2` time(2),
  IN `a_year` year,
  IN `a_geometry` geometry,
  IN `a_point` point,
  IN `a_line` linestring,
  IN `a_polygon` polygon,
  IN `a_mpoint` multipoint,
  IN `a_mline` multilinestring,
  IN `a_mpolygon` multipolygon,
  IN `a_geoms` geomcollection
)
SELECT 1
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ANSI_QUOTES,NO_BACKSLASH_ESCAPES';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`ansi`(
  IN `x\` int
)
    COMMENT 'back\slash'
SELECT "x\", '\'
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`close_order`(
  IN `a` int,
  IN `b` int
)
SELECT a
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER $3$
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`close_orders`(
  IN `older_than` datetime(6),
  OUT `closed` int unsigned,
  INOUT `note` varchar(200),
  OUT `state` enum('DONE','FAILED')
)
    COMMENT ' closes the customer''s "old" orders; */ with \\ and ünïcode\nin two lines '
    MODIFIES SQL DATA
    SQL SECURITY INVOKER
BEGIN
  -- a comment; with a quote ' and
  -- DELIMITER ;
  DECLARE marker varchar(50) DEFAULT 'x;;';
  IF note IS NULL THEN
    SET note = 'it\'s $$ // \\ ;', marker = _utf8mb4'a''b;
DELIMITER ;
';
  END IF;
  /* a block; comment */
  SET closed = 0, state = 'DONE';
END
$3$
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`it's a ``proc``; žluť`(
  IN `a-b` int,
  IN `from` int,
  IN `it``s` int,
  IN `at@sign` int
)
SELECT 1
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`recalculate`(
  IN `a` int,
  IN `b` int
)
    COMMENT 'the procedure'
SELECT a
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app_reporting`;
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app_reporting`.`recalculate`(
  IN `day` date
)
SELECT day
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`active_orders` AS select `app`.`orders`.`id` AS `id`,`app`.`orders`.`status` AS `status`,`app`.`orders`.`express` AS `express`,`app`.`orders`.`note` AS `note` from `app`.`orders`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`big_orders` AS with recursive `steps` (`n`) as (select 1 AS `1` union all select (`steps`.`n` + 1) AS ```n`` + 1` from `steps` where (`steps`.`n` < 3)), `big` as (select `app`.`orders`.`id` AS `id` from `app`.`orders` where (`app`.`orders`.`note` <> ')')) select `big`.`id` AS `id`,`steps`.`n` AS `n` from (`big` join `steps`);
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`counts` AS select `app`.`orders`.`id` AS `id` from `app`.`orders` union select count(0) AS `count(0)` from `app`.`customers`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`event_marks` AS select `app`.`events`.`marks` AS `marks`,`app`.`events`.`open` AS `open` from `app`.`events`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`event_names` AS select `app`.`events`.`seq` AS `seq`,`app`.`events`.`name` AS `name`,`app`.`events`.`name_length` AS `name_length` from `app`.`events`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`first_ids` (`first`) AS (select `app`.`orders`.`id` AS `id` from `app`.`orders` limit 1) union all (select `app`.`order_items`.`id` AS `id` from `app`.`order_items` limit 1);
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`item_lines` AS select `app`.`order_items`.`id` AS `id`,`app`.`order_items`.`sku` AS `sku`,`app`.`order_items`.`total` AS `total` from `app`.`order_items`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`item_prices` (`item`,`price`) AS select `app`.`order_items`.`id` AS `id`,`app`.`order_items`.`unit_price` AS `unit_price` from `app`.`order_items`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`measures` AS select sum(`app`.`sites`.`depth`) AS `depth`,avg(`app`.`sites`.`height`) AS `height`,max(`app`.`sites`.`width`) AS `width`,ifnull(max(`app`.`sites`.`depth`),1) AS `deepest`,1e3 AS `thousand` from `app`.`sites`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`numbers` AS select 1 AS `one`,'from' AS `text` union select 2 AS `2`,'x' AS `x` limit 1;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`odd_names` AS select `app`.`events`.`name` AS `we``ird, name`,`app`.`events`.`seq` AS `AS` from `app`.`events`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`order_labels` AS select `app`.`orders`.`id` AS `id`,`app`.`Order_Label`(`app`.`orders`.`id`) AS `label`,`discount`(1.5,2) AS `discount` from `app`.`orders`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`order_totals` AS select `o`.`id` AS `order_id`,count(`i`.`id`) AS `items`,sum(`i`.`total`) AS `total`,cast(`o`.`created_at` as date) AS `ordered_on` from (`app`.`orders` `o` left join `app`.`order_items` `i` on((`i`.`order_id` = `o`.`id`))) group by `o`.`id`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`site_extremes` AS select max(`app`.`sites`.`features`) AS `features`,`app`.`sites`.`opened` AS `opened`,any_value(`app`.`sites`.`code`) AS `code`,any_value(`app`.`sites`.`photo`) AS `photo`,any_value(`app`.`sites`.`position`) AS `position`,any_value(`app`.`sites`.`area`) AS `area`,st_union(any_value(`app`.`sites`.`area`),any_value(`app`.`sites`.`areas`)) AS `areas`,any_value(`app`.`sites`.`kind`) AS `kind`,any_value(`app`.`sites`.`memo`) AS `memo`,any_value(`app`.`sites`.`essay`) AS `essay` from `app`.`sites` group by `app`.`sites`.`opened`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`site_list` AS select `app`.`sites`.`id` AS `id`,`app`.`sites`.`kind` AS `kind`,`app`.`sites`.`features` AS `features`,`app`.`sites`.`memo` AS `memo`,`app`.`sites`.`essay` AS `essay`,`app`.`sites`.`label` AS `label`,`app`.`sites`.`opened` AS `opened`,`app`.`sites`.`closed` AS `closed`,`app`.`sites`.`code` AS `code`,`app`.`sites`.`icon` AS `icon`,`app`.`sites`.`photo` AS `photo`,`app`.`sites`.`plan` AS `plan`,`app`.`sites`.`scan` AS `scan`,`app`.`sites`.`anywhere` AS `anywhere`,`app`.`sites`.`position` AS `position`,`app`.`sites`.`fence` AS `fence`,`app`.`sites`.`area` AS `area`,`app`.`sites`.`gates` AS `gates`,`app`.`sites`.`roads` AS `roads`,`app`.`sites`.`areas` AS `areas`,`app`.`sites`.`everything` AS `everything`,`app`.`sites`.`width` AS `width`,`app`.`sites`.`height` AS `height`,`app`.`sites`.`depth` AS `depth`,`app`.`sites`.`digest` AS `digest`,`app`.`sites`.`token` AS `token`,`app`.`sites`.`mark` AS `mark`,`app`.`sites`.`signature` AS `signature`,`app`.`sites`.`nothing` AS `nothing`,`app`.`sites`.`drawers` AS `drawers`,`app`.`sites`.`drawer_pairs` AS `drawer_pairs`,`app`.`sites`.`owner` AS `owner`,`app`.`sites`.`embedding` AS `embedding`,`app`.`sites`.`any_embedding` AS `any_embedding` from `app`.`sites`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app`.`value_rows` AS values row(1,concat('a, ','b')),row(2,'c');
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app_reporting`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app_reporting`.`busy_days` AS select `app_reporting`.`daily_sales`.`day` AS `day`,`app_reporting`.`daily_sales`.`orders` AS `orders` from `app_reporting`.`daily_sales`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app_reporting`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app_reporting`.`labelled_days` AS select `day_label`(`app_reporting`.`daily_sales`.`day`) AS `label` from `app_reporting`.`daily_sales`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app_reporting`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app_reporting`.`monthly_sales` AS select extract(year_month from `app_reporting`.`daily_sales`.`day`) AS `month`,sum(`app_reporting`.`daily_sales`.`amount`) AS `amount` from `app_reporting`.`daily_sales` group by extract(year_month from `app_reporting`.`daily_sales`.`day`);
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

USE `app_reporting`;
SET SESSION sql_mode = @session_sql_mode;
CREATE ALGORITHM=UNDEFINED DEFINER=`root`@`%` SQL SECURITY DEFINER VIEW `app_reporting`.`sales_totals` (`days`,`amount`) AS select count(0) AS `count(0)`,sum(`app_reporting`.`daily_sales`.`amount`) AS `sum(``amount``)` from `app_reporting`.`daily_sales`;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

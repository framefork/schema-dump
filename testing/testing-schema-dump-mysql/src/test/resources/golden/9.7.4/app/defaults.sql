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

CREATE FUNCTION `app`.`Order_Label`(
  `order` bigint unsigned
) RETURNS varchar(20) CHARACTER SET latin1 COLLATE latin1_bin
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`discount`(
  `rate` decimal(5,2),
  `days` int unsigned
) RETURNS decimal(12,4)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`is_open`() RETURNS tinyint(1)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`orderLabels`() RETURNS set('a;\nb','c')
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`orders`() RETURNS int
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`origin`() RETURNS point
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`recalculate`(
  `a` int
) RETURNS int
    COMMENT 'the	function\r\n in  lines\n'
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`seen_at`() RETURNS datetime(6)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`settings`() RETURNS json
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`total_items`() RETURNS bigint unsigned
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app_reporting`.`day_label`(
  `day` date
) RETURNS char(10)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app_reporting`.`day_labels`() RETURNS int
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE PROCEDURE `app`.`all_types`(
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
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app`.`ansi`(
  IN `x\` int
)
    COMMENT 'back\\slash'
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app`.`close_order`(
  IN `a` int,
  IN `b` int
)
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app`.`close_orders`(
  IN `older_than` datetime(6),
  OUT `closed` int unsigned,
  INOUT `note` varchar(200),
  OUT `state` enum('DONE','FAILED')
)
    COMMENT ' closes the customer''s "old" orders; */ with \\ and ünïcode\nin two lines '
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app`.`it's a ``proc``; žluť`(
  IN `a-b` int,
  IN `from` int,
  IN `it``s` int,
  IN `at@sign` int
)
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app`.`recalculate`(
  IN `a` int,
  IN `b` int
)
    COMMENT 'the procedure'
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

CREATE PROCEDURE `app_reporting`.`recalculate`(
  IN `day` date
)
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `status` enum('NEW','PAID','SHIPPED','CANCELLED') NOT NULL DEFAULT 'NEW' COMMENT 'how far the order''s delivery is '
-- @column `express` tinyint(1) NOT NULL DEFAULT '0'
-- @column `note` varchar(200) DEFAULT NULL COMMENT ' free text, it''s optional'
CREATE VIEW `app`.`active_orders` AS select NULL AS `id`, NULL AS `status`, NULL AS `express`, NULL AS `note` from DUAL where false;

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `n` bigint DEFAULT NULL
CREATE VIEW `app`.`big_orders` AS select NULL AS `id`, NULL AS `n` from DUAL where false;

-- @column `id` decimal(20,0) NOT NULL DEFAULT '0'
CREATE VIEW `app`.`counts` AS select NULL AS `id` from DUAL where false;

-- @column `marks` bit(3) DEFAULT NULL
-- @column `open` bit(1) NOT NULL DEFAULT 'b''0'''
CREATE VIEW `app`.`event_marks` AS select NULL AS `marks`, NULL AS `open` from DUAL where false;

-- @column `seq` bigint unsigned NOT NULL DEFAULT '0'
-- @column `name` varchar(50) NOT NULL DEFAULT '/*!80000 x */' COMMENT 'it''s /*!80023 INVISIBLE */ or \\'' not'
-- @column `name_length` int DEFAULT NULL
CREATE VIEW `app`.`event_names` AS select NULL AS `seq`, NULL AS `name`, NULL AS `name_length` from DUAL where false;

-- @column `first` bigint unsigned NOT NULL DEFAULT '0'
CREATE VIEW `app`.`first_ids` AS select NULL AS `first` from DUAL where false;

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `sku` char(12) NOT NULL COMMENT 'stock keeping unit '
-- @column `total` decimal(14,2) DEFAULT NULL
CREATE VIEW `app`.`item_lines` AS select NULL AS `id`, NULL AS `sku`, NULL AS `total` from DUAL where false;

-- @column `item` bigint unsigned NOT NULL DEFAULT '0'
-- @column `price` decimal(12,2) NOT NULL
CREATE VIEW `app`.`item_prices` AS select NULL AS `item`, NULL AS `price` from DUAL where false;

-- @column `depth` double DEFAULT NULL
-- @column `height` double(23,6) DEFAULT NULL
-- @column `width` float(7,4) DEFAULT NULL
-- @column `deepest` float NOT NULL DEFAULT '0'
-- @column `thousand` double NOT NULL DEFAULT '0'
CREATE VIEW `app`.`measures` AS select NULL AS `depth`, NULL AS `height`, NULL AS `width`, NULL AS `deepest`, NULL AS `thousand` from DUAL where false;

-- @column `one` bigint NOT NULL DEFAULT '0'
-- @column `text` varchar(4) NOT NULL DEFAULT ''
CREATE VIEW `app`.`numbers` AS select NULL AS `one`, NULL AS `text` from DUAL where false;

-- @column `we``ird, name` varchar(50) NOT NULL DEFAULT '/*!80000 x */' COMMENT 'it''s /*!80023 INVISIBLE */ or \\'' not'
-- @column `AS` bigint unsigned NOT NULL DEFAULT '0'
CREATE VIEW `app`.`odd_names` AS select NULL AS `we``ird, name`, NULL AS `AS` from DUAL where false;

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `label` varchar(20) DEFAULT NULL
-- @column `discount` decimal(12,4) DEFAULT NULL
CREATE VIEW `app`.`order_labels` AS select NULL AS `id`, NULL AS `label`, NULL AS `discount` from DUAL where false;

-- @column `order_id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `items` bigint NOT NULL DEFAULT '0'
-- @column `total` decimal(36,2) DEFAULT NULL
-- @column `ordered_on` date DEFAULT NULL
CREATE VIEW `app`.`order_totals` AS select NULL AS `order_id`, NULL AS `items`, NULL AS `total`, NULL AS `ordered_on` from DUAL where false;

-- @column `features` set('PARKING','it''s','24/7') DEFAULT NULL COMMENT 'what it has'
-- @column `opened` year NOT NULL DEFAULT '2020'
-- @column `code` tinytext DEFAULT NULL
-- @column `photo` blob DEFAULT NULL
-- @column `position` geometry NOT NULL DEFAULT ''
-- @column `area` geometry DEFAULT NULL
-- @column `areas` geometry DEFAULT NULL
-- @column `kind` varchar(9) DEFAULT NULL
-- @column `memo` mediumtext CHARACTER SET utf16 DEFAULT NULL
-- @column `essay` longtext CHARACTER SET utf32 DEFAULT NULL
CREATE VIEW `app`.`site_extremes` AS select NULL AS `features`, NULL AS `opened`, NULL AS `code`, NULL AS `photo`, NULL AS `position`, NULL AS `area`, NULL AS `areas`, NULL AS `kind`, NULL AS `memo`, NULL AS `essay` from DUAL where false;

-- @column `id` int NOT NULL
-- @column `kind` enum('WAREHOUSE','it''s','a,b') DEFAULT NULL
-- @column `features` set('PARKING','it''s','24/7') NOT NULL DEFAULT 'PARKING,24/7' COMMENT 'what it has'
-- @column `memo` text CHARACTER SET utf16 DEFAULT NULL
-- @column `essay` longtext CHARACTER SET utf32 DEFAULT NULL
-- @column `label` tinytext CHARACTER SET ucs2 DEFAULT NULL
-- @column `opened` year NOT NULL DEFAULT '2020'
-- @column `closed` year DEFAULT NULL
-- @column `code` tinytext DEFAULT NULL
-- @column `icon` tinyblob DEFAULT NULL
-- @column `photo` blob DEFAULT NULL
-- @column `plan` mediumblob NOT NULL
-- @column `scan` longblob DEFAULT NULL
-- @column `anywhere` geometry DEFAULT NULL
-- @column `position` point NOT NULL
-- @column `fence` linestring DEFAULT NULL COMMENT 'around	\r\nit\r'
-- @column `area` polygon DEFAULT NULL
-- @column `gates` multipoint DEFAULT NULL
-- @column `roads` multilinestring DEFAULT NULL
-- @column `areas` multipolygon DEFAULT NULL
-- @column `everything` geomcollection DEFAULT NULL
-- @column `width` float(7,4) DEFAULT NULL
-- @column `height` double(10,2) unsigned DEFAULT NULL
-- @column `depth` float unsigned DEFAULT NULL
-- @column `digest` binary(4) NOT NULL DEFAULT '0x6162'
-- @column `token` varbinary(9) DEFAULT '0x'
-- @column `mark` varbinary(9) DEFAULT '0xC5BE5C270A'
-- @column `signature` varbinary(9) DEFAULT '0xFF41'
-- @column `nothing` varbinary(3) DEFAULT ''
-- @column `drawers` int NOT NULL DEFAULT '3'
-- @column `drawer_pairs` int DEFAULT NULL
-- @column `owner` bigint unsigned DEFAULT NULL
-- @column `embedding` vector(3) DEFAULT NULL
-- @column `any_embedding` vector(2048) NOT NULL COMMENT 'of any size'
CREATE VIEW `app`.`site_list` AS select NULL AS `id`, NULL AS `kind`, NULL AS `features`, NULL AS `memo`, NULL AS `essay`, NULL AS `label`, NULL AS `opened`, NULL AS `closed`, NULL AS `code`, NULL AS `icon`, NULL AS `photo`, NULL AS `plan`, NULL AS `scan`, NULL AS `anywhere`, NULL AS `position`, NULL AS `fence`, NULL AS `area`, NULL AS `gates`, NULL AS `roads`, NULL AS `areas`, NULL AS `everything`, NULL AS `width`, NULL AS `height`, NULL AS `depth`, NULL AS `digest`, NULL AS `token`, NULL AS `mark`, NULL AS `signature`, NULL AS `nothing`, NULL AS `drawers`, NULL AS `drawer_pairs`, NULL AS `owner`, NULL AS `embedding`, NULL AS `any_embedding` from DUAL where false;

-- @column `column_0` bigint NOT NULL DEFAULT '0'
-- @column `column_1` varchar(4) DEFAULT NULL
CREATE VIEW `app`.`value_rows` AS select NULL AS `column_0`, NULL AS `column_1` from DUAL where false;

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

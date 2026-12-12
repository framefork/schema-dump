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

CREATE FUNCTION `app`.`orders`() RETURNS int
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `app`.`recalculate`(
  `a` int
) RETURNS int
    COMMENT 'the	function\r\n in  lines\n'
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE PROCEDURE `app`.`recalculate`(
  IN `a` int,
  IN `b` int
)
    COMMENT 'the procedure'
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The jOOQ schema snapshot holds only the signature of this procedure';

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `label` varchar(20) DEFAULT NULL
-- @column `discount` decimal(12,4) DEFAULT NULL
CREATE VIEW `app`.`order_labels` AS select NULL AS `id`, NULL AS `label`, NULL AS `discount` from DUAL where false;

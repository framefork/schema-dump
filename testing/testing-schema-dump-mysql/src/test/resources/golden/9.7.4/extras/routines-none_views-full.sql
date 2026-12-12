CREATE TABLE `extras`.`orders` (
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
  KEY `orders_note_lower` ((lower(`note`)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='one row per order';

-- @column `id` bigint unsigned NOT NULL DEFAULT '0'
-- @column `total` decimal(14,2) DEFAULT NULL
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `extras`.`expensive` AS select `app`.`order_items`.`id` AS `id`,`app`.`order_items`.`total` AS `total` from `app`.`order_items` where (`app`.`order_items`.`total` > 10);

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;
SET @session_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'NO_AUTO_VALUE_ON_ZERO';

CREATE DATABASE IF NOT EXISTS `table_facts` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER DATABASE `table_facts` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `table_facts`.`child` (
  `id` int NOT NULL,
  `p` int NOT NULL,
  `q` int NOT NULL,
  `x` int NOT NULL,
  `y` int NOT NULL,
  `z` int NOT NULL,
  `note` varchar(50) NOT NULL DEFAULT 'it''s',
  `tag` varchar(60) DEFAULT (concat(_utf8mb4'a',_utf8mb4'b\'c',_utf8mb4'd\\e')),
  `label` varchar(80) GENERATED ALWAYS AS (concat(`note`,_utf8mb4'\'',_utf8mb4'\\')) VIRTUAL,
  `g` point NOT NULL /*!80003 SRID 0 */,
  `body` text,
  PRIMARY KEY (`id`),
  UNIQUE KEY `sn_fk` (`p`,`q`),
  KEY `child_note_desc` (`note` DESC,`id`),
  KEY `child_hidden` (`q`) /*!80000 INVISIBLE */,
  SPATIAL KEY `child_g` (`g`),
  KEY `child_xyz` (`z`,`y`,`x`),
  KEY `child_label` ((concat(`note`,_utf8mb4'\'-\\',`p`)),((`q` + 1))),
  FULLTEXT KEY `child_body` (`body`),
  CONSTRAINT `child_xyz` FOREIGN KEY (`z`, `y`, `x`) REFERENCES `parent` (`a`, `b`, `c`) ON DELETE CASCADE,
  CONSTRAINT `sn_fk` FOREIGN KEY (`p`) REFERENCES `parent` (`id`),
  CONSTRAINT `child_note_quotes` CHECK ((`note` <> _utf8mb4'it\'s a \\ "test"')) /*!80016 NOT ENFORCED */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `table_facts`.`parent` (
  `c` int NOT NULL,
  `b` int NOT NULL,
  `a` int NOT NULL,
  `id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `parent_abc` (`a`,`b`,`c`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET FOREIGN_KEY_CHECKS = 1;
SET SESSION sql_mode = @session_sql_mode;

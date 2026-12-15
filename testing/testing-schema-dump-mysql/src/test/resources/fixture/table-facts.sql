-- Tables whose facts information_schema writes otherwise than SHOW CREATE TABLE, in a database of their own: a unique key and a foreign key of one name, a
-- foreign key of several columns to a unique key in another order, quotes and backslashes in a check, an expression default and a generated column,
-- functional, spatial, fulltext, descending and invisible indexes. It runs as root, one statement at a time.

CREATE DATABASE `table_facts`;

CREATE TABLE `table_facts`.`parent` (
  `c` int NOT NULL,
  `b` int NOT NULL,
  `a` int NOT NULL,
  `id` int NOT NULL PRIMARY KEY,
  UNIQUE KEY `parent_abc` (`a`, `b`, `c`)
);

CREATE TABLE `table_facts`.`child` (
  `id` int NOT NULL PRIMARY KEY,
  `p` int NOT NULL,
  `q` int NOT NULL,
  `x` int NOT NULL,
  `y` int NOT NULL,
  `z` int NOT NULL,
  `note` varchar(50) NOT NULL DEFAULT 'it''s',
  `tag` varchar(60) DEFAULT (concat('a', 'b\'c', 'd\\e')),
  `label` varchar(80) GENERATED ALWAYS AS (concat(`note`, '\'', '\\')) VIRTUAL,
  `g` point NOT NULL SRID 0,
  `body` text,
  UNIQUE KEY `sn_fk` (`p`, `q`),
  KEY `child_note_desc` (`note` DESC, `id`),
  KEY `child_hidden` (`q`) INVISIBLE,
  KEY `child_label` ((concat(`note`, '\'-\\', `p`)), ((`q` + 1))),
  SPATIAL KEY `child_g` (`g`),
  FULLTEXT KEY `child_body` (`body`),
  CONSTRAINT `sn_fk` FOREIGN KEY (`p`) REFERENCES `table_facts`.`parent` (`id`),
  CONSTRAINT `child_xyz` FOREIGN KEY (`z`, `y`, `x`) REFERENCES `table_facts`.`parent` (`a`, `b`, `c`) ON DELETE CASCADE,
  CONSTRAINT `child_note_quotes` CHECK (`note` <> 'it\'s a \\ "test"') NOT ENFORCED
);

-- What only MySQL 9 has, added to the fixture schema on the 9.7 image. It runs as root, one statement at a time, after schema.sql and routines.sql.

ALTER TABLE `app`.`sites` ADD COLUMN `embedding` vector(3) DEFAULT NULL, ADD COLUMN `any_embedding` vector NOT NULL COMMENT 'of any size';

CREATE OR REPLACE VIEW `app`.`site_list` AS SELECT * FROM `app`.`sites`;

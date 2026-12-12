CREATE FUNCTION `scripts`.`embedding`(
  `v` vector(5)
) RETURNS vector(3)
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

CREATE FUNCTION `scripts`.`twice`(
  `a` int
) RETURNS int
    NO SQL
RETURN (SELECT 1 UNION ALL SELECT 2);

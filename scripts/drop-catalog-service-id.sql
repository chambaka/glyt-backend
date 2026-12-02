-- Fix: Field 'service_id' doesn't have a default value on POST /api/v1/quotations
-- Cause: Hibernate ddl-auto=update never drops columns after catalog pricing was removed.
-- Run against the golyt MySQL database, then retry the quote (no API restart required).

USE golyt;

-- Drop FK on quotations.service_id if present
SET @fk := (
  SELECT CONSTRAINT_NAME
  FROM information_schema.KEY_COLUMN_USAGE
  WHERE table_schema = DATABASE()
    AND table_name = 'quotations'
    AND column_name = 'service_id'
    AND referenced_table_name IS NOT NULL
  LIMIT 1
);
SET @sql := IF(@fk IS NULL, 'SELECT 1', CONCAT('ALTER TABLE quotations DROP FOREIGN KEY `', @fk, '`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Drop quotations.service_id if present
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE table_schema = DATABASE() AND table_name = 'quotations' AND column_name = 'service_id'
);
SET @sql := IF(@col = 0, 'SELECT 1', 'ALTER TABLE quotations DROP COLUMN service_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Optional: bookings.service_id
SET @fk := (
  SELECT CONSTRAINT_NAME
  FROM information_schema.KEY_COLUMN_USAGE
  WHERE table_schema = DATABASE()
    AND table_name = 'bookings'
    AND column_name = 'service_id'
    AND referenced_table_name IS NOT NULL
  LIMIT 1
);
SET @sql := IF(@fk IS NULL, 'SELECT 1', CONCAT('ALTER TABLE bookings DROP FOREIGN KEY `', @fk, '`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE table_schema = DATABASE() AND table_name = 'bookings' AND column_name = 'service_id'
);
SET @sql := IF(@col = 0, 'SELECT 1', 'ALTER TABLE bookings DROP COLUMN service_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

DROP TABLE IF EXISTS services;
DROP TABLE IF EXISTS catalog_services;

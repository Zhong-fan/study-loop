USE study_course;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='study_course' AND TABLE_NAME='course' AND COLUMN_NAME='short_name')=0,
  'ALTER TABLE course ADD COLUMN short_name VARCHAR(20) DEFAULT NULL COMMENT ''课程简称'' AFTER name','SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

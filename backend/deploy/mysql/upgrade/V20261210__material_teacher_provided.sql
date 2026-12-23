USE study_course;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='study_course' AND TABLE_NAME='material' AND COLUMN_NAME='teacher_provided')=0,
  'ALTER TABLE material ADD COLUMN teacher_provided TINYINT NOT NULL DEFAULT 0 COMMENT ''1=老师发的资料'' AFTER source_priority','SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

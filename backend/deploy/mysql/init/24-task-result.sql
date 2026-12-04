USE study_course;

-- 异步任务结果与进度
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'task' AND COLUMN_NAME = 'result_json') = 0,
  'ALTER TABLE task ADD COLUMN result_json JSON NULL',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'task' AND COLUMN_NAME = 'progress') = 0,
  'ALTER TABLE task ADD COLUMN progress INT NOT NULL DEFAULT 0',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

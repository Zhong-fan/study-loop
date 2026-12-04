USE study_review;

-- 模拟卷蓝图：题型分布、每题分值、总分、时长
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'quiz' AND COLUMN_NAME = 'total_score') = 0,
  'ALTER TABLE quiz ADD COLUMN total_score DOUBLE NULL',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'quiz' AND COLUMN_NAME = 'duration_minutes') = 0,
  'ALTER TABLE quiz ADD COLUMN duration_minutes INT NULL',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'quiz' AND COLUMN_NAME = 'blueprint_json') = 0,
  'ALTER TABLE quiz ADD COLUMN blueprint_json JSON NULL',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'quiz_item' AND COLUMN_NAME = 'score') = 0,
  'ALTER TABLE quiz_item ADD COLUMN score DOUBLE NOT NULL DEFAULT 1',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE quiz SET total_score = question_count WHERE total_score IS NULL;

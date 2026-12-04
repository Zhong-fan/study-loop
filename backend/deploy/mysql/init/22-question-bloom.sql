USE study_review;

-- 题目认知层级：REMEMBER / UNDERSTAND / APPLY / ANALYZE
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'question' AND COLUMN_NAME = 'bloom') = 0,
  'ALTER TABLE question ADD COLUMN bloom VARCHAR(20) NULL',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

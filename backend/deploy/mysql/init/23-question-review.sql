USE study_review;

-- 题目审核状态：PENDING 待审 / ACCEPTED 通过 / REJECTED 拒绝
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'question' AND COLUMN_NAME = 'review_status') = 0,
  'ALTER TABLE question ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT ''ACCEPTED''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

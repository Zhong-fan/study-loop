-- 学习内容来源：老师提供 / 自己找的 / 待确认；真实考题来源类型与题目结构
USE study_course;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'material' AND COLUMN_NAME = 'source_scope') = 0,
  'ALTER TABLE material ADD COLUMN source_scope VARCHAR(16) NOT NULL DEFAULT ''UNCONFIRMED'' COMMENT ''TEACHER=老师提供 SELF=自己找的 UNCONFIRMED=来源待确认'' AFTER teacher_provided',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 老数据：明确标记过老师提供、以及大纲，自动进入老师范围；其余保持待确认，等待学生确认。
UPDATE material
SET source_scope = 'TEACHER'
WHERE source_scope = 'UNCONFIRMED'
  AND (teacher_provided = 1 OR source_type IN ('REVIEW', 'SYLLABUS'));

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'real_exam' AND COLUMN_NAME = 'source_kind') = 0,
  'ALTER TABLE real_exam ADD COLUMN source_kind VARCHAR(32) NOT NULL DEFAULT ''OTHER_EXAM'' COMMENT ''TEACHER_ASSIGNMENT/TEACHER_LAB/OTHER_SCHOOL_FINAL/COMPETITION/CET6/POSTGRAD_408/OTHER_EXAM'' AFTER title',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'real_exam_item' AND COLUMN_NAME = 'options_json') = 0,
  'ALTER TABLE real_exam_item ADD COLUMN options_json TEXT NULL COMMENT ''原题选项 JSON'' AFTER stem',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'real_exam_item' AND COLUMN_NAME = 'analysis') = 0,
  'ALTER TABLE real_exam_item ADD COLUMN analysis TEXT NULL COMMENT ''原题解析，可空'' AFTER answer',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_course' AND TABLE_NAME = 'real_exam_item' AND COLUMN_NAME = 'source_quote') = 0,
  'ALTER TABLE real_exam_item ADD COLUMN source_quote TEXT NULL COMMENT ''原题在来源页中的原文片段'' AFTER page_no',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

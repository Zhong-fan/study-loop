-- 预测卷保存生成时的老师范围/大纲知识点覆盖快照，避免后续资料范围变化后无法解释当时覆盖。
USE study_review;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'prediction_paper'
                 AND COLUMN_NAME = 'teacher_knowledge_total') = 0,
  'ALTER TABLE prediction_paper ADD COLUMN teacher_knowledge_total INT NOT NULL DEFAULT 0 COMMENT ''生成时老师范围知识点总数'' AFTER question_count',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'prediction_paper'
                 AND COLUMN_NAME = 'covered_teacher_knowledge') = 0,
  'ALTER TABLE prediction_paper ADD COLUMN covered_teacher_knowledge INT NOT NULL DEFAULT 0 COMMENT ''本卷覆盖的老师范围知识点数'' AFTER teacher_knowledge_total',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'prediction_paper'
                 AND COLUMN_NAME = 'outline_knowledge_total') = 0,
  'ALTER TABLE prediction_paper ADD COLUMN outline_knowledge_total INT NOT NULL DEFAULT 0 COMMENT ''生成时复习大纲/教学大纲知识点总数'' AFTER covered_teacher_knowledge',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'study_review' AND TABLE_NAME = 'prediction_paper'
                 AND COLUMN_NAME = 'covered_outline_knowledge') = 0,
  'ALTER TABLE prediction_paper ADD COLUMN covered_outline_knowledge INT NOT NULL DEFAULT 0 COMMENT ''本卷覆盖的大纲知识点数'' AFTER outline_knowledge_total',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

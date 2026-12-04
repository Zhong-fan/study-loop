USE study_review;

-- 模拟卷蓝图：题型分布、每题分值、总分、时长
ALTER TABLE quiz
    ADD COLUMN total_score DOUBLE NULL COMMENT '卷面总分' AFTER question_count,
    ADD COLUMN duration_minutes INT NULL COMMENT '建议时长（分钟）' AFTER total_score,
    ADD COLUMN blueprint_json JSON NULL COMMENT '组卷蓝图快照' AFTER duration_minutes;

ALTER TABLE quiz_item
    ADD COLUMN score DOUBLE NOT NULL DEFAULT 1 COMMENT '本题分值' AFTER sort;

UPDATE quiz SET total_score = question_count WHERE total_score IS NULL;

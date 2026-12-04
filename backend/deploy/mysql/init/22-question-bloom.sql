USE study_review;

-- 题目认知层级：REMEMBER / UNDERSTAND / APPLY / ANALYZE
ALTER TABLE question
    ADD COLUMN bloom VARCHAR(20) NULL COMMENT '认知层级' AFTER type;

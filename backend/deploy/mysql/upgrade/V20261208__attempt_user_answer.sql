USE study_review;

ALTER TABLE attempt
    ADD COLUMN user_answer TEXT DEFAULT NULL COMMENT '用户作答 JSON' AFTER cost_ms;


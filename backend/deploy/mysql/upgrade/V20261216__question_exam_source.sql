USE study_review;
ALTER TABLE question
    ADD COLUMN source_exam_item_id BIGINT DEFAULT NULL COMMENT '真题整卷来源条目' AFTER material_id,
    ADD UNIQUE KEY uk_question_exam_item (user_id, source_exam_item_id);
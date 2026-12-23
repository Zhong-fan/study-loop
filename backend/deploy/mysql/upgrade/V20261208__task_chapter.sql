USE study_course;

ALTER TABLE task
    ADD COLUMN chapter_id BIGINT DEFAULT NULL COMMENT '知识点抽取的章节' AFTER material_id,
    ADD KEY idx_task_chapter (material_id, chapter_id);


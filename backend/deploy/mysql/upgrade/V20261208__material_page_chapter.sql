USE study_course;

ALTER TABLE material_page
    ADD COLUMN chapter_id BIGINT DEFAULT NULL COMMENT '教材拆章后的所属章节' AFTER user_id,
    ADD KEY idx_page_chapter (material_id, chapter_id);


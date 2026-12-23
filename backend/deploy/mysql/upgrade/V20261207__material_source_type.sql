-- 资料增加来源类型/优先级，用于区分课件、作业、实验、教材
USE study_course;

ALTER TABLE material
    ADD COLUMN source_type VARCHAR(20) NOT NULL DEFAULT 'LECTURE'
        COMMENT 'LECTURE/REVIEW/TEXTBOOK/LAB/ASSIGNMENT/OTHER' AFTER file_type,
    ADD COLUMN source_priority TINYINT NOT NULL DEFAULT 3
        COMMENT '1 最高，9 最低' AFTER source_type;

UPDATE material SET source_type = 'REVIEW', source_priority = 2
WHERE title LIKE '%复习提纲%';

UPDATE material SET source_type = 'SYLLABUS', source_priority = 1
WHERE title LIKE '%教学大纲%';

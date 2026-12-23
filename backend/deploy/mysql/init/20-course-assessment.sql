USE study_course;

-- 课程考核方案：从课件抽取的期末成绩构成，抽不到时落默认方案
CREATE TABLE IF NOT EXISTS course_assessment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    scheme_json JSON NOT NULL,
    source_type VARCHAR(16) NOT NULL DEFAULT 'DEFAULT',
    source_material_id BIGINT NULL,
    source_page INT NULL,
    quote TEXT NULL,
    confidence DECIMAL(4,3) NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_course_assessment_course (course_id),
    KEY idx_course_assessment_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

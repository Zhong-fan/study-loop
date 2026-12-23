USE study_course;
CREATE TABLE IF NOT EXISTS knowledge_topic (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    course_id   BIGINT       NOT NULL,
    chapter_id  BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    summary     VARCHAR(500) DEFAULT NULL,
    importance  TINYINT      NOT NULL DEFAULT 3,
    created_at  DATETIME     NOT NULL,
    deleted     BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_topic_chapter (chapter_id, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='章节归并主题';

CREATE TABLE IF NOT EXISTS knowledge_topic_member (
    topic_id     BIGINT NOT NULL,
    knowledge_id BIGINT NOT NULL,
    PRIMARY KEY (topic_id, knowledge_id),
    KEY idx_member_knowledge (knowledge_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主题与原始知识点映射';

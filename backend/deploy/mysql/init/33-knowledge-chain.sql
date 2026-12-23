USE study_course;
-- 知识串：出题主单位。一个 CHAIN 是有顺序的解题/思维路线；POINT 是单点事实，供客观题使用。
CREATE TABLE IF NOT EXISTS knowledge_chain (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  course_id BIGINT NOT NULL,
  chapter_id BIGINT NOT NULL,
  name VARCHAR(120) NOT NULL,
  kind VARCHAR(16) NOT NULL DEFAULT 'CHAIN' COMMENT 'CHAIN 多步知识串 / POINT 单点知识',
  core_question VARCHAR(500) NULL COMMENT '这条串在解决什么问题',
  summary VARCHAR(1000) NULL,
  step_count INT NOT NULL DEFAULT 0,
  topic_ids VARCHAR(1000) NULL COMMENT '来源主题 id，逗号分隔',
  knowledge_ids TEXT NULL COMMENT '参与知识点 id，逗号分隔',
  fingerprint VARCHAR(64) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_chain_chapter (chapter_id, deleted),
  KEY idx_chain_course (course_id, deleted),
  KEY idx_chain_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS knowledge_chain_step (
  id BIGINT NOT NULL AUTO_INCREMENT,
  chain_id BIGINT NOT NULL,
  step_no INT NOT NULL,
  action VARCHAR(120) NULL COMMENT '这一步做什么：识别/计算/判断/转化...',
  description VARCHAR(1000) NULL,
  topic_ids VARCHAR(1000) NULL,
  knowledge_ids TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chain_step (chain_id, step_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
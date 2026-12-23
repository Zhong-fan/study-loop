-- 异步生成题目任务：前端提交后立即返回，轮询状态
USE study_review;

CREATE TABLE IF NOT EXISTS generation_task (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id         BIGINT       NOT NULL COMMENT '归属用户',
    course_id       BIGINT       NOT NULL COMMENT '课程 id',
    chapter_id      BIGINT       DEFAULT NULL COMMENT '章节 id；空表示整门课',
    status          VARCHAR(20)  NOT NULL COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
    progress        INT          NOT NULL DEFAULT 0 COMMENT '0-100',
    knowledge_count INT          NOT NULL DEFAULT 0 COMMENT '使用知识点数',
    generated_count INT          NOT NULL DEFAULT 0 COMMENT '成功生成题目数',
    failed_count    INT          NOT NULL DEFAULT 0 COMMENT '失败数',
    message         VARCHAR(500) DEFAULT NULL COMMENT '失败原因/提示',
    created_at      DATETIME     NOT NULL COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_user_status (user_id, status),
    KEY idx_chapter (course_id, chapter_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='异步出题任务';

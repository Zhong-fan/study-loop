-- 课程级题目准备计划：一门课一次规划所有章节，章节是独立 checkpoint
USE study_review;

CREATE TABLE IF NOT EXISTS generation_plan (
    id                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id           BIGINT      NOT NULL COMMENT '归属学生',
    course_id         BIGINT      NOT NULL COMMENT '课程 id',
    status            VARCHAR(20) NOT NULL COMMENT 'PENDING/RUNNING/PARTIAL/SUCCESS/FAILED',
    total_chapters    INT         NOT NULL DEFAULT 0 COMMENT '计划章节数',
    done_chapters     INT         NOT NULL DEFAULT 0 COMMENT '已成功章节数',
    failed_chapters   INT         NOT NULL DEFAULT 0 COMMENT '失败章节数',
    message           VARCHAR(500) DEFAULT NULL COMMENT '最近状态说明',
    created_at        DATETIME    NOT NULL,
    updated_at        DATETIME    NOT NULL,
    PRIMARY KEY (id),
    KEY idx_user_course (user_id, course_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='课程级出题计划';

ALTER TABLE generation_task
    ADD COLUMN plan_id BIGINT DEFAULT NULL COMMENT '所属课程计划' AFTER id,
    ADD COLUMN chapter_title VARCHAR(100) DEFAULT NULL COMMENT '章节标题快照' AFTER chapter_id,
    ADD COLUMN fingerprint VARCHAR(64) DEFAULT NULL COMMENT '章节知识点指纹' AFTER chapter_title,
    ADD COLUMN attempts INT NOT NULL DEFAULT 0 COMMENT '尝试次数' AFTER status,
    ADD COLUMN gen_limit INT NOT NULL DEFAULT 0 COMMENT '本次最多覆盖知识点数；0=整章' AFTER attempts,
    ADD KEY idx_plan (plan_id);

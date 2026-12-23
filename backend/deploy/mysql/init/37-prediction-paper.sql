USE study_review;

-- 预测套卷：每次生成保存一套，列表按套展示，点进去按顺序做题。
CREATE TABLE IF NOT EXISTS prediction_paper (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id        BIGINT       NOT NULL COMMENT '所属用户',
    course_id      BIGINT       NOT NULL COMMENT '所属课程',
    title          VARCHAR(100) NOT NULL COMMENT '套卷标题',
    question_count INT          NOT NULL DEFAULT 0 COMMENT '题目数量',
    teacher_knowledge_total INT NOT NULL DEFAULT 0 COMMENT '生成时老师范围知识点总数',
    covered_teacher_knowledge INT NOT NULL DEFAULT 0 COMMENT '本卷覆盖的老师范围知识点数',
    outline_knowledge_total INT NOT NULL DEFAULT 0 COMMENT '生成时复习大纲/教学大纲知识点总数',
    covered_outline_knowledge INT NOT NULL DEFAULT 0 COMMENT '本卷覆盖的大纲知识点数',
    items_json     JSON         NOT NULL COMMENT '预测题目与依据快照（按顺序）',
    created_at     DATETIME     NOT NULL COMMENT '生成时间',
    PRIMARY KEY (id),
    KEY idx_prediction_paper_user_course (user_id, course_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '预测套卷';

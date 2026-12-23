USE study_review;

CREATE TABLE IF NOT EXISTS quiz_review_task (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    quiz_id     BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    question_id BIGINT       NOT NULL,
    rating      INT          NOT NULL DEFAULT 0,
    status      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts    INT          NOT NULL DEFAULT 0,
    last_error  VARCHAR(200) DEFAULT NULL,
    created_at  DATETIME     NOT NULL,
    updated_at  DATETIME     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_quiz_question (quiz_id, question_id),
    KEY idx_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='交卷复习回流 outbox';

ALTER TABLE attempt
    ADD COLUMN outbox_id BIGINT DEFAULT NULL COMMENT '交卷 outbox 幂等键' AFTER question_id,
    ADD UNIQUE KEY uk_attempt_outbox (outbox_id);

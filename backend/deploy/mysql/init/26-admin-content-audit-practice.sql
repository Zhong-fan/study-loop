USE study_review;

-- 管理员内容模式审计：谁在什么时候改/删了谁的内容
CREATE TABLE IF NOT EXISTS admin_content_audit (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_id    BIGINT       NOT NULL COMMENT '管理员用户 id',
    owner_id    BIGINT       NOT NULL COMMENT '内容归属用户 id',
    method      VARCHAR(10)  NOT NULL,
    path        VARCHAR(255) NOT NULL,
    status      INT          NOT NULL,
    created_at  DATETIME     NOT NULL,
    INDEX idx_audit_actor (actor_id, created_at),
    INDEX idx_audit_owner (owner_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

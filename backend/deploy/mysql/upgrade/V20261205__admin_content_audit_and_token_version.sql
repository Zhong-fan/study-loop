-- 2026-12-05 升级：管理员内容模式审计 + token_version
-- 可重复执行；已有库从 24 之后升级到当前版本。

-- ===== 25-admin-content-audit.sql =====
USE study_course;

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


-- ===== 26-admin-content-audit-practice.sql =====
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


-- ===== 27-token-version.sql =====
USE study_auth;

-- 账号禁用/角色变更时递增；JWT 携带 ver，网关与 Redis 中的版本比对
SET @col := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'study_auth' AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'token_version'
);
SET @ddl := IF(@col = 0,
    'ALTER TABLE sys_user ADD COLUMN token_version INT NOT NULL DEFAULT 0 COMMENT ''token 版本，禁用/改角色时递增''',
    'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


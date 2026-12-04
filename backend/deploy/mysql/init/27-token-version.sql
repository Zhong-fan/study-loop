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

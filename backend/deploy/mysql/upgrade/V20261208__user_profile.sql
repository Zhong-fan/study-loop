USE study_auth;

ALTER TABLE sys_user
    ADD COLUMN email  VARCHAR(120) DEFAULT NULL COMMENT '邮箱' AFTER nickname,
    ADD COLUMN avatar MEDIUMTEXT DEFAULT NULL COMMENT '头像 URL 或 data URL' AFTER email,
    ADD UNIQUE KEY uk_email (email);


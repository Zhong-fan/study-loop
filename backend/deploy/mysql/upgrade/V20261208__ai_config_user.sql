-- AI 配置按学生隔离；user_id=0 为平台共享
USE study_ai;

ALTER TABLE ai_config
    ADD COLUMN user_id BIGINT NOT NULL DEFAULT 0 COMMENT '0=平台共享，其余=学生 id' AFTER id,
    ADD KEY idx_ai_config_user (user_id, active);

UPDATE ai_config SET user_id = 0 WHERE user_id IS NULL OR user_id = 0;

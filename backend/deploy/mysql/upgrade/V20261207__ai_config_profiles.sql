-- AI 配置从单行升级为多方案；现有配置保留并命名为 OpenCode Go
USE study_ai;

ALTER TABLE ai_config
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '配置方案 id',
    ADD COLUMN name VARCHAR(60) NOT NULL DEFAULT '默认方案' COMMENT '方案名称' AFTER id,
    ADD COLUMN active TINYINT NOT NULL DEFAULT 0 COMMENT '是否当前启用：只能一套为 1' AFTER name,
    ADD KEY idx_ai_config_active (active);

UPDATE ai_config
SET name = 'OpenCode Go', active = 1
WHERE id = 1;

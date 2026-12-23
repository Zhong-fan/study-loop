-- AI 配置：每个学生可保存多套方案；user_id=0 是平台共享，同一用户只有一套 active=1
USE study_ai;

CREATE TABLE IF NOT EXISTS ai_config (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '配置方案 id',
    user_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '0=平台共享，其余=学生 id',
    name        VARCHAR(60)  NOT NULL DEFAULT '默认方案' COMMENT '方案名称',
    active      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否当前启用：只能一套为 1',
    enabled     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用 AI',
    base_url    VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容地址',
    model       VARCHAR(100) NOT NULL COMMENT '模型名',
    api_key_enc VARCHAR(512) NULL COMMENT 'AES-GCM 加密后的 key',
    updated_by  BIGINT       NULL COMMENT '最后修改人',
    updated_at  DATETIME     NOT NULL COMMENT '最后修改时间',
    PRIMARY KEY (id),
    KEY idx_ai_config_active (active),
    KEY idx_ai_config_user (user_id, active)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI 配置方案';

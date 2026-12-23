USE study_review;
ALTER TABLE question
    ADD COLUMN analysis_version INT NOT NULL DEFAULT 0 COMMENT '解析质量版本：0=旧解析待重写，1=已按新标准生成' AFTER analysis,
    ADD COLUMN analysis_attempts INT NOT NULL DEFAULT 0 COMMENT '旧解析重写尝试次数' AFTER analysis_version;

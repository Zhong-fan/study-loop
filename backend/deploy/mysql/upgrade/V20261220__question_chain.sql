USE study_review;
ALTER TABLE question
    ADD COLUMN chain_id BIGINT NULL COMMENT 'knowledge chain id' AFTER knowledge_id,
    ADD COLUMN chain_name VARCHAR(120) NULL COMMENT 'knowledge chain name' AFTER chain_id;
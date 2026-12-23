USE study_course;
ALTER TABLE knowledge_chain
    ADD COLUMN ai_failed TINYINT NOT NULL DEFAULT 0 COMMENT 'AI consolidation failed; retry later' AFTER fingerprint;
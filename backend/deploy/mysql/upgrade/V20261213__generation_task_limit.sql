USE study_review;

ALTER TABLE generation_task
    ADD COLUMN gen_limit INT NOT NULL DEFAULT 0 COMMENT '本次最多覆盖知识点数；0=整章' AFTER attempts;

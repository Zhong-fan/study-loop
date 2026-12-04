USE study_course;

-- 异步任务结果与进度
ALTER TABLE task
    ADD COLUMN result_json JSON NULL COMMENT '任务结果快照' AFTER error_msg,
    ADD COLUMN progress INT NOT NULL DEFAULT 0 COMMENT '0-100' AFTER result_json;

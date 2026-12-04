USE study_review;

-- 题目审核状态：PENDING 待审 / ACCEPTED 通过 / REJECTED 拒绝
ALTER TABLE question
    ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'ACCEPTED' COMMENT '审核状态' AFTER difficulty;

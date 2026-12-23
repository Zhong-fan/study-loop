USE study_review;
ALTER TABLE quiz_answer
    ADD COLUMN self_rating TINYINT NULL COMMENT 'subjective self-review: 2 correct, 0 wrong' AFTER correct;
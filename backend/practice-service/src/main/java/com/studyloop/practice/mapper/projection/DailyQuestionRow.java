package com.studyloop.practice.mapper.projection;

import lombok.Data;

import java.time.LocalDateTime;

/** attempt + question 的扁平行，options/answer 仍是 JSON 字符串。 */
@Data
public class DailyQuestionRow {

    private Long attemptId;
    private Long questionId;
    private String stem;
    private String type;
    private String options;
    private String answer;
    private String analysis;
    private Double score;
    private Long costMs;
    private LocalDateTime answeredAt;
}

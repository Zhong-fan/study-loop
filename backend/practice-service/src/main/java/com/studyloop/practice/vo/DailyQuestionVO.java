package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 某天详情里的一道题，包含展开所需的题干、选项、答案和解析。 */
@Data
public class DailyQuestionVO {

    private Long attemptId;
    private Long questionId;
    private String stem;
    private String type;
    private List<String> options = new ArrayList<>();
    private List<String> answer = new ArrayList<>();
    private String analysis;
    private Double score;
    private boolean correct;
    private Long costMs;
    private LocalDateTime answeredAt;
}

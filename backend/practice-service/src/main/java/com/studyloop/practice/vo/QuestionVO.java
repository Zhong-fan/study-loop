package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 题目详情（编辑页用）。
 * <p>
 * 这里包含 answer 和 analysis，因为题目是用户自己录的；
 * 复习页不要用这个类，用 DueQuestionVO，否则答案会提前泄露。
 */
@Data
public class QuestionVO {

    private Long id;
    private Long courseId;
    private Long chapterId;
    private Long knowledgeId;
    private Long materialId;
    private Integer pageNo;
    private String quote;
    private String type;
    private String bloom;
    private String stem;
    private List<String> options;
    private List<String> answer;
    private String analysis;
    private Integer difficulty;
    private String reviewStatus;
    private Integer status;
    private LocalDateTime createdAt;
}

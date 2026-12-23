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
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class QuestionVO {

    private Long id;
    private Long courseId;
    private Long chapterId;
    private Long knowledgeId;
    private Long chainId;
    private String chainName;
    private Long materialId;
    private Long sourceExamItemId;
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

    // 错题本补充字段（仅 wrongBook 填充）
    private List<String> lastUserAnswer;
    private Long wrongCount;
    private LocalDateTime lastWrongAt;
}

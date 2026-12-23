package com.studyloop.practice.vo;

import lombok.Data;

/** 整卷入口：客观题走 quiz，简答题走整卷自评。 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class ExamPaperStartVO {
    private String mode;          // QUIZ / SELF_REVIEW
    private Long quizId;          // QUIZ 模式
    private Long examId;
    private Long courseId;
    private Integer objectiveCount;
    private Integer selfReviewCount;
    private String message;
}

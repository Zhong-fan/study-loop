package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;

/**
 * 交卷结果。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class QuizResultVO {

    private Long quizId;

    /** 百分制 */
    private double score;

    /** 卷面得分（非百分制） */
    private double earnedScore;

    /** 卷面总分 */
    private double totalScore;

    private int total;

    private int correctCount;
    private int selfReviewCount;

    private List<Item> items;

    // [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
    @Data
    public static class Item {
        private Long questionId;
        private String type;
        private String stem;
        private List<String> yourAnswer;
        private List<String> correctAnswer;
        private double score;
        private boolean selfReview;
        private String chainName;
        private Integer selfRating;

    /** 卷面得分（非百分制） */
    private double earnedScore;

    /** 卷面总分 */
    private double totalScore;
        private String analysis;
    }
}

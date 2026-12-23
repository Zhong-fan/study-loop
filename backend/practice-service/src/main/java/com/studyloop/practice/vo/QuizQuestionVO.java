package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;

/**
 * 答题时看到的一道题：没有答案，没有解析。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class QuizQuestionVO {

    private Long questionId;
    private String type;
    private String stem;
    private List<String> options;
    private Integer difficulty;
    private Integer sort;
    private Double score;
    private String chainName;
}

package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;

/**
 * 今日待练的一道题（不含答案）。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class DueQuestionVO {

    private Long questionId;

    private Long knowledgeId;

    private String type;

    private String stem;

    private List<String> options;

    private Integer difficulty;
}

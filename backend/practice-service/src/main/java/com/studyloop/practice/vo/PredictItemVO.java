package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;

// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class PredictItemVO {

    private Long questionId;
    private String type;
    private String stem;

    /** 这道题挂在哪些知识点上 */
    private List<Long> knowledgeIds;

    /** 这道题的最高权重，代表"可能考"的程度 */
    private Double weight;

    /** 出题依据，直接给前端展示 */
    private String reason;

    /** 依据的原文片段与页码，前端展开用 */
    private String evidenceQuote;

    private Integer evidencePage;
}

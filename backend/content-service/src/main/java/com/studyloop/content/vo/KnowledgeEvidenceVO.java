package com.studyloop.content.vo;

import lombok.Data;

/**
 * 知识点证据：给前端展示"这个知识点为什么重要、出自哪一页"。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class KnowledgeEvidenceVO {

    private Long knowledgeId;
    private Long materialId;
    private Integer pageNo;
    private String quote;

    /** KEYWORD / VISUAL / REPEAT / EXAMPLE / OUTLINE */
    private String signalType;

    private Double weight;

    /** 该证据所在页的完整文本，出题时作为上下文；前端列表不展示 */
    private String pageText;
}

package com.studyloop.content.vo;

import lombok.Data;

/**
 * 带权重的知识点：预测卷按它分配题量。
 * weight 由证据信号、出现次数、重要度合成，全部可解释。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class WeightedKnowledgeVO {

    private Long knowledgeId;
    private String name;
    private Integer importance;

    /** 综合权重 0~1 */
    private Double weight;

    /** 证据条数 */
    private Integer evidenceCount;

    /** 强调词命中次数（重点/必考/掌握） */
    private Integer keywordCount;

    /** 例题命中次数 */
    private Integer exampleCount;

    /** 出现过的页码，去重后拼接，便于展示"出自哪几页" */
    private String pages;

    /** 最有代表性的一条证据（优先强调词），用于界面展开原文 */
    private String topQuote;

    private Integer topPage;

    /** 是否来自复习大纲/教学大纲；预测与复习优先照顾这些知识点 */
    private Boolean outline;
}

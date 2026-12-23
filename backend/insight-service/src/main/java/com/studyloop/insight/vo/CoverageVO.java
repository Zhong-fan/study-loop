package com.studyloop.insight.vo;

import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class CoverageVO {

    /** 课程下知识点总数（来自内容服务） */
    private long totalKnowledge;

    /** 练过的知识点数 */
    private long practiced;

    /** 正确率 ≥ 0.8 且练过至少 2 次，算掌握 */
    private long mastered;

    /** mastered / totalKnowledge，0~1 */
    private double coverage;
}

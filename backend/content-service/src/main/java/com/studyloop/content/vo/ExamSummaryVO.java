package com.studyloop.content.vo;

import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class ExamSummaryVO {
    private Long id;
    private Long courseId;
    private String title;
    private String sourceKind;
    private Integer examYear;
    private String school;
    private Long materialId;
    private Long itemCount;
}

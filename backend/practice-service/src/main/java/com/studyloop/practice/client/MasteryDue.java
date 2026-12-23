package com.studyloop.practice.client;

import lombok.Data;

import java.time.LocalDate;

/**
 * 覆盖服务返回的掌握度快照。
 * <p>
 * 练习服务只关心"下次什么时候复习"，其余字段备用，不参与判分。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：减少样板代码，让类专注于数据或配置语义；它不参与事务或数据库访问。
@Data
public class MasteryDue {

    private Long knowledgeId;

    private Integer totalCount;

    private Integer correctCount;

    private Double accuracy;

    private Integer stage;

    private LocalDate nextReview;

    /** 1 = 单点会做但综合不会（换问法就不会） */
    private Integer transferFlag;
}

package com.studyloop.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("generation_task")
public class GenerationTask {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    private Long userId;

    private Long courseId;

    private Long chapterId;

    private String chapterTitle;

    private String fingerprint;

    /** PENDING / RUNNING / SUCCESS / FAILED */
    private String status;

    private Integer attempts;

    /** 本次任务最多覆盖的知识点数；0 表示整章 */
    private Integer genLimit;

    private Integer progress;

    private Integer knowledgeCount;

    private Integer generatedCount;

    private Integer failedCount;

    private String message;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}

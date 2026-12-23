package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识点证据：一条知识点在原文里的出处。
 * <p>
 * 押题的可解释性全靠它——学生点开一个知识点，
 * 能看到它出现在第几页、原文怎么写的、是不是老师标了"必考"。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("knowledge_evidence")
public class KnowledgeEvidence {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long knowledgeId;

    private Long materialId;

    private Integer pageNo;

    private String quote;

    /** KEYWORD / VISUAL / REPEAT / EXAMPLE / OUTLINE */
    private String signalType;

    private Double weight;

    /** 0 未校验 1 已校验 */
    private Integer verified;

    private LocalDateTime createdAt;
}

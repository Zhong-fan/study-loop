package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("real_exam_item")
public class RealExamItem {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long examId;

    private Integer seq;

    private String itemType;

    private String stem;

    /** 原题选项 JSON 数组；主观题为空数组 */
    private String optionsJson;

    private String answer;

    /** 原题解析，可空 */
    private String analysis;

    private BigDecimal score;

    private Integer pageNo;

    /** 原题在来源页中的原文片段 */
    private String sourceQuote;

    /** 题干归一化键，导入去重用 */
    private String stemKey;

    private Integer deleted;

    private Long knowledgeId;

    private Long chapterId;

    private LocalDateTime createdAt;
}

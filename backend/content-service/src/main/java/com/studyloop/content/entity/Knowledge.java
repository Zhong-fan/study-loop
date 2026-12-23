package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识点（节）。
 * <p>
 * 章下面是节，节就是一个知识点，是复习与统计的最小单位。
 * 页码指回资料，复习时可以跳回原文。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("knowledge")
public class Knowledge {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    /** 所属章 */
    private Long chapterId;

    private String name;

    /** 归一化名称键，课程内唯一，用于去重 */
    private String nameKey;

    /** CONCEPT 概念 / SKILL 方法 / CASE 案例 */
    private String type;

    /** 重要度 1-5，用来给试卷加权 */
    private Integer importance;

    private Integer pageNo;

    private Long materialId;

    private LocalDateTime createdAt;

    private Long deleted;
}

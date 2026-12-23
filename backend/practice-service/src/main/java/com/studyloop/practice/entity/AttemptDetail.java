package com.studyloop.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 一次作答里，某个知识点的得分。
 * <p>
 * 有了它，"单选对了但大题没答出来"才能被看见：
 * 同一个知识点会有 SINGLE 和 COMPOSITE 两种情境的记录。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("attempt_detail")
public class AttemptDetail {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long attemptId;

    private Long knowledgeId;

    private String questionType;

    /** SINGLE 单点情境 / COMPOSITE 综合情境 */
    private String context;

    private Double weight;

    /** 该知识点在本题的得分率 0~1 */
    private Double score;
}

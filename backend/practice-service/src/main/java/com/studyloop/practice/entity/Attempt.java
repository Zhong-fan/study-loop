package com.studyloop.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一次作答记录。
 * <p>
 * 这是「业务流水」：谁在什么时候对哪道题得了多少分、由谁判定；
 * 掌握度和覆盖率由 insight 服务根据它累计出来。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("attempt")
public class Attempt {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long questionId;

    /** 交卷 outbox 幂等键；普通单题作答为空 */
    private Long outboxId;

    /** 题目挂的知识点，为空时不计入覆盖 */
    private Long knowledgeId;

    /** 0~1 */
    private Double score;

    /** AUTO 客观题自动 / SELF 自评 / AI 大模型判 */
    private String grader;

    private Long costMs;

    /** 用户作答，JSON 数组；用于错题导出 */
    private String userAnswer;

    private LocalDateTime answeredAt;

    /** 掌握度是否已投影成功 */
    private Integer synced;

    private Integer syncAttempts;

    private String lastSyncError;
}

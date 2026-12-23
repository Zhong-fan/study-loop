package com.studyloop.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一份自测卷。
 * <p>
 * 组卷只抽客观题：主观题没法自动判分，混进来会让"交卷即出分"这件事不成立。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("quiz")
public class Quiz {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    private String title;

    private Integer questionCount;

    /** 卷面总分；老卷子为空时按题目数算 */
    private Double totalScore;

    /** 建议时长（分钟） */
    private Integer durationMinutes;

    /** 组卷蓝图快照 */
    private String blueprintJson;

    /** 0 进行中，1 已交卷 */
    private Integer status;

    /** 百分制得分，交卷后才有 */
    private Double score;

    private LocalDateTime createdAt;

    private LocalDateTime submittedAt;
}

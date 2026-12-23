package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程表对应的实体，字段和 course 表一一对应。
 * <p>
 * 注意：这里没有用 Lombok 的 @Builder、@Accessors 之类，
 * 就是为了让 get/set 一眼能看懂，排查问题时不用猜生成了什么方法。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("course")
public class Course {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属用户，所有查询都必须带上它 */
    private Long userId;

    private String name;

    /** 课程简称，列表和卡片优先展示 */
    private String shortName;

    private String description;

    /** 前端用的颜色标记，比如 #409EFF */
    private String color;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 0 正常，1 已删除。不做物理删除，方便以后恢复 */
    private Integer deleted;
}

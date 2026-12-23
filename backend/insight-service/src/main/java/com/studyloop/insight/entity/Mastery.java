package com.studyloop.insight.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 知识点掌握度：一个用户在一个知识点上的练习记录。
 * <p>
 * 它替代了原来的 SM-2 复习卡：不再维护 ease / repetitions，
 * 而是按「1 / 3 / 7 / 14 天」四档阶梯排下次复习。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("mastery")
public class Mastery {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long knowledgeId;

    /** 所属课程：覆盖率按课程统计，不能只按用户 */
    private Long courseId;

    private Integer totalCount;

    private Integer correctCount;

    private Double accuracy;

    /** 阶梯序号 0~3，对应 1/3/7/14 天 */
    private Integer stage;

    private LocalDate nextReview;

    /** 单点题（单选/判断/填空）正确率 */
    private Double surfaceAccuracy;

    /** 综合题按评分点拆出来的得分率 */
    private Double deepAccuracy;

    private Integer surfaceCount;

    private Integer deepCount;

    /** 1 表示"会背不会用" */
    private Integer transferFlag;

    private LocalDateTime updatedAt;
}

package com.studyloop.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 题目（错题）。
 * <p>
 * options 和 answer 存的是 JSON 字符串，不是关联表：
 * 题型有六种，拆成选项表会多出两张表、多一次 join，
 * 而这里从来不需要"按选项内容做 SQL 查询"。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("question")
public class Question {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    private Long chapterId;

    /** 归属知识点（节），统计和排期都以它为单位 */
    private Long knowledgeId;

    /** 所属知识串 id/name；旧题或单点题为空 */
    private Long chainId;
    private String chainName;

    /** 题目来自哪份资料（可选）。存 id 而不是标题，资料改名不影响 */
    private Long materialId;

    /** 真题整卷来源条目；普通题目为空 */
    private Long sourceExamItemId;

    /** 来自第几页，和资料解析出的页码一致 */
    private Integer pageNo;

    /** 出题时选中的那段原文，复习时用来"回看原文" */
    private String quote;

    /** SINGLE 单选 / MULTIPLE 多选 / JUDGE 判断 / BLANK 填空 / SUBJECTIVE 主观 / IMAGE 图片 */
    private String type;

    /** 认知层级：REMEMBER / UNDERSTAND / APPLY / ANALYZE */
    private String bloom;

    private String stem;

    /** JSON 数组，如 ["A. 红黑树", "B. 二叉堆"]；判断题和主观题为空 */
    private String options;

    /** JSON 数组，如 ["A"] 或 ["A","C"]；填空题是多个可接受答案 */
    private String answer;

    private String analysis;

    /** 解析质量版本：0=旧解析待重写，1=已按新标准生成 */
    private Integer analysisVersion;

    /** 旧解析重写尝试次数，避免无限重试 */
    private Integer analysisAttempts;

    private Integer difficulty;

    /** PENDING 待审 / ACCEPTED 通过 / REJECTED 拒绝 */
    private String reviewStatus;

    /** 0 待复习，1 已掌握 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private Integer deleted;
}

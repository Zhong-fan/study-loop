package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 资料里的一页。
 * <p>
 * PDF 上传后先抽纯文本；解析流水线再把这一页交给大模型，
 * 产出结构化块、强调信号和原始题目，存到下面的 JSON 字段里。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("material_page")
public class MaterialPage {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long materialId;

    private Long userId;

    /** 教材按目录拆章后，这一页归属的章节 */
    private Long chapterId;

    /** 从 1 开始，和阅读器显示的页码一致 */
    private Integer pageNo;

    /** 纯文本，解析前先用它兜底 */
    private String content;

    /** 结构化块 JSON（blocks） */
    private String blocks;

    /** 强调信号 JSON（emphasis） */
    private String emphasis;

    /** SLIDE / PDF / IMAGE / DOC */
    private String docType;

    /** PENDING / SUCCESS / NEEDS_REVIEW */
    private String parseStatus;

    /** 解析警告 JSON 数组 */
    private String parseWarnings;

    private LocalDateTime createdAt;
}

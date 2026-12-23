package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 解析任务。
 * <p>
 * 上传资料后立刻解析，所以任务从 RUNNING 直接到 SUCCESS/FAILED；
 * 留这张表是为了以后换成异步队列时，状态机不用改。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("task")
public class Task {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long materialId;

    /** 知识点抽取任务所属章节；普通解析任务为空 */
    private Long chapterId;

    /** PARSE 解析 / OCR 识别 / KNOWLEDGE_EXTRACT 知识点抽取 */
    private String type;

    /** PENDING / RUNNING / SUCCESS / FAILED */
    private String status;

    private Integer retryCount;

    private String errorMsg;

    /** 任务结果 JSON（异步知识点抽取） */
    private String resultJson;

    /** 0-100 */
    private Integer progress;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}

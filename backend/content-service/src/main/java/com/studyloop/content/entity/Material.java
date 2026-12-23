package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 课程资料（课件文件）。
 * <p>
 * 数据库里只存文件的"钥匙"（fileKey），文件本体放在磁盘或对象存储里。
 * 这样换存储方式时只需要改 FileStorage 的实现，表和业务代码都不用动。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("material")
public class Material {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long courseId;

    /** 可以没有章节，表示"还没归类" */
    private Long chapterId;

    private String title;

    /** 用户上传时的原始文件名，下载时还原给它 */
    private String fileName;

    /** 存储层的路径，不是给前端用的 */
    private String fileKey;

    private Long fileSize;

    private String fileType;

    /** LECTURE / REVIEW / TEXTBOOK / LAB / ASSIGNMENT / OTHER */
    private String sourceType;

    /** 1=老师发的资料，权重更高 */
    private Integer teacherProvided;

    /** TEACHER=老师提供，SELF=自己找的，UNCONFIRMED=来源待确认 */
    private String sourceScope;

    /** 1 最高，9 最低；用于来源权重 */
    private Integer sourcePriority;

    private LocalDateTime createdAt;

    private Integer deleted;
}

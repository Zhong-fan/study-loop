package com.studyloop.content.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 返回给前端的资料结构。
 * <p>
 * 注意没有 fileKey：存储路径属于内部实现，前端只需要 downloadUrl。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class MaterialVO {

    private Long id;
    private Long courseId;
    private Long chapterId;
    private String title;
    private String fileName;
    private Long fileSize;
    private String fileType;
    private String sourceType;
    private Integer sourcePriority;
    private Integer teacherProvided;
    private String sourceScope;
    private String downloadUrl;
    private LocalDateTime createdAt;
}

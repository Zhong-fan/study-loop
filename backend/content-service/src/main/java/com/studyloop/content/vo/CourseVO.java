package com.studyloop.content.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 返回给前端的课程结构。
 * <p>
 * 只放前端需要的字段：userId、deleted 这类内部字段不出现在这里。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class CourseVO {

    private Long id;
    private String name;
    private String shortName;
    private String description;
    private String color;
    private LocalDateTime createdAt;
}

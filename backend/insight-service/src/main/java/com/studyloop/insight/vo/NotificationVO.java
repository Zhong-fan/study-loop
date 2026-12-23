package com.studyloop.insight.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 站内信对外 VO：不暴露 userId / dedupKey。 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class NotificationVO {

    private Long id;
    private String type;
    private String title;
    private String content;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
}

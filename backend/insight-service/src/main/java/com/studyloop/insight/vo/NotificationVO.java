package com.studyloop.insight.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 站内信对外 VO：不暴露 userId / dedupKey。 */
@Data
public class NotificationVO {

    private Long id;
    private String type;
    private String title;
    private String content;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
}

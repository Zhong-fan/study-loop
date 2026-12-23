package com.studyloop.practice.job;

import com.studyloop.practice.service.QuizReviewOutboxService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 兜底扫描已由 QuizReviewOutboxService 自带 @Scheduled；此 bean 保留扩展点。 */
// [注解] @Component：通用 Spring 组件：注册为 Bean 后与 @Scheduled 配合成为后台任务；它属于任务线程，不接收 HTTP 请求，也不直接暴露给 Gateway。
@Component
public class QuizReviewOutboxJob {
    private final QuizReviewOutboxService outboxService;

    public QuizReviewOutboxJob(QuizReviewOutboxService outboxService) {
        this.outboxService = outboxService;
    }
}

package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.practice.entity.QuizReviewTask;
import com.studyloop.practice.mapper.QuizReviewTaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class QuizReviewOutboxService {
    private static final Logger LOG = LoggerFactory.getLogger(QuizReviewOutboxService.class);
    private final QuizReviewTaskMapper mapper;
    private final ReviewService reviewService;

    public QuizReviewOutboxService(QuizReviewTaskMapper mapper, ReviewService reviewService) {
        this.mapper = mapper;
        this.reviewService = reviewService;
    }

    /** 在交卷事务内落 outbox；重复交卷由唯一键兜底。 */
    public void enqueue(Long quizId, Long userId, List<long[]> reviews) {
        for (long[] review : reviews) {
            QuizReviewTask task = new QuizReviewTask();
            task.setQuizId(quizId);
            task.setUserId(userId);
            task.setQuestionId(review[0]);
            task.setRating((int) review[1]);
            task.setStatus("PENDING");
            task.setAttempts(0);
            task.setCreatedAt(LocalDateTime.now());
            task.setUpdatedAt(LocalDateTime.now());
            try {
                mapper.insert(task);
            } catch (DuplicateKeyException ignored) {
                // 同一份卷子同一道题只回流一次
            }
        }
    }

    /** 提交后立即尝试；失败留在 PENDING，由定时任务补投。 */
    public void processQuiz(Long quizId) {
        process(mapper.selectList(new QueryWrapper<QuizReviewTask>()
                .eq("quiz_id", quizId).eq("status", "PENDING").orderByAsc("id")));
    }

    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(initialDelayString = "${app.quiz-outbox.initial-delay-ms:15000}",
            fixedDelayString = "${app.quiz-outbox.interval-ms:30000}")
    public void processPending() {
        process(mapper.selectList(new QueryWrapper<QuizReviewTask>()
                .eq("status", "PENDING").orderByAsc("id").last("LIMIT 20")));
    }

    private void process(List<QuizReviewTask> tasks) {
        for (QuizReviewTask task : tasks) {
            int claimed = mapper.update(null, new UpdateWrapper<QuizReviewTask>()
                    .eq("id", task.getId()).eq("status", "PENDING")
                    .set("status", "RUNNING")
                    .setSql("attempts = attempts + 1")
                    .set("updated_at", LocalDateTime.now()));
            if (claimed != 1) continue;
            try {
                reviewService.applyQuizReview(task.getUserId(), task.getQuestionId(), task.getRating(), task.getId());
                mapDone(task.getId());
            } catch (Exception e) {
                int attempts = task.getAttempts() == null ? 1 : task.getAttempts() + 1;
                String status = attempts >= 3 ? "FAILED" : "PENDING";
                mapper.update(null, new UpdateWrapper<QuizReviewTask>()
                        .eq("id", task.getId())
                        .set("status", status)
                        .set("last_error", truncate(e.getMessage()))
                        .set("updated_at", LocalDateTime.now()));
                LOG.warn("交卷复习回流失败 task={} status={}", task.getId(), status, e);
            }
        }
    }

    private void mapDone(Long id) {
        mapper.update(null, new UpdateWrapper<QuizReviewTask>()
                .eq("id", id).set("status", "DONE").set("last_error", null)
                .set("updated_at", LocalDateTime.now()));
    }

    private String truncate(String s) {
        if (s == null) return "未知错误";
        return s.length() <= 190 ? s : s.substring(0, 190);
    }
}

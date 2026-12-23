package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.practice.entity.GenerationTask;
import com.studyloop.practice.mapper.GenerationTaskMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;

// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class QuestionGenerateTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(QuestionGenerateTaskService.class);

    private static final long STALE_MINUTES = 10;

    private final GenerationTaskMapper taskMapper;
    private final QuestionGenerateService generateService;
    private final Semaphore permits = new Semaphore(2);
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "question-generate-heartbeat");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "question-generate");
        thread.setDaemon(true);
        return thread;
    });

    public QuestionGenerateTaskService(GenerationTaskMapper taskMapper, QuestionGenerateService generateService) {
        this.taskMapper = taskMapper;
        this.generateService = generateService;
    }

    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void requeueInterruptedTasks() {
        GenerationTask patch = new GenerationTask();
        patch.setStatus("PENDING");
        patch.setMessage("服务重启，已重新排队");
        patch.setUpdatedAt(LocalDateTime.now());
        taskMapper.update(patch, new QueryWrapper<GenerationTask>()
                .eq("status", "RUNNING")
                .isNull("plan_id")
                .lt("updated_at", LocalDateTime.now().minusMinutes(2)));
    }

    // [注解] @PreDestroy：容器销毁 Bean 前的回调：用于关闭线程池和释放资源，与 @PostConstruct 成对管理后台任务的生命周期，避免进程退出后仍继续写库。
    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
        heartbeat.shutdownNow();
    }

    public Long start(Long userId, Long courseId, Long chapterId, int limit) {
        failIfStale(userId, courseId, chapterId);
        GenerationTask running = taskMapper.selectOne(new QueryWrapper<GenerationTask>()
                .eq("user_id", userId)
                .eq("course_id", courseId)
                .eq(chapterId != null, "chapter_id", chapterId)
                .isNull(chapterId == null, "chapter_id")
                .isNull("plan_id")
                .in("status", "PENDING", "RUNNING")
                .last("LIMIT 1"));
        if (running != null) {
            return running.getId();
        }

        GenerationTask task = new GenerationTask();
        task.setUserId(userId);
        task.setCourseId(courseId);
        task.setChapterId(chapterId);
        task.setStatus("PENDING");
        task.setAttempts(0);
        task.setGenLimit(limit);
        task.setProgress(0);
        task.setKnowledgeCount(0);
        task.setGeneratedCount(0);
        task.setFailedCount(0);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);
        return task.getId();
    }

    /** DB 队列：多实例下用条件更新抢占，避免同一任务被重复执行。 */
    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(fixedDelay = 3000)
    public void dispatch() {
        for (GenerationTask task : taskMapper.selectList(new QueryWrapper<GenerationTask>()
                .eq("status", "PENDING")
                .isNull("plan_id")
                .orderByAsc("id")
                .last("LIMIT 2"))) {
            if (!permits.tryAcquire()) {
                return;
            }
            int claimed = taskMapper.update(null, new UpdateWrapper<GenerationTask>()
                    .eq("id", task.getId())
                    .eq("status", "PENDING")
                    .set("status", "RUNNING")
                    .set("progress", 10)
                    .setSql("attempts = COALESCE(attempts, 0) + 1")
                    .set("updated_at", LocalDateTime.now()));
            if (claimed != 1) {
                permits.release();
                continue;
            }
            try {
                executor.submit(() -> {
                    try {
                        run(task.getId(), task.getUserId(), task.getCourseId(),
                                task.getChapterId(), task.getGenLimit() == null ? 0 : task.getGenLimit());
                    } finally {
                        permits.release();
                    }
                });
            } catch (RuntimeException e) {
                permits.release();
                update(task.getId(), "PENDING", 0, task.getKnowledgeCount(), task.getGeneratedCount(),
                        task.getFailedCount(), "调度失败，已重新排队");
                LOG.warn("提交出题任务失败 taskId={}", task.getId(), e);
            }
        }
    }

    /** RUNNING 超过 10 分钟视为 worker 丢失；未超过重试次数则重新排队。 */
    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void recoverStaleRunning() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(STALE_MINUTES);
        taskMapper.update(null, new UpdateWrapper<GenerationTask>()
                .eq("status", "RUNNING")
                .isNull("plan_id")
                .lt("updated_at", cutoff)
                .lt("attempts", 3)
                .set("status", "PENDING")
                .set("message", "任务超时，已重新排队")
                .set("updated_at", LocalDateTime.now()));
        taskMapper.update(null, new UpdateWrapper<GenerationTask>()
                .eq("status", "RUNNING")
                .isNull("plan_id")
                .lt("updated_at", cutoff)
                .ge("attempts", 3)
                .set("status", "FAILED")
                .set("message", "任务超时，已重试 3 次")
                .set("updated_at", LocalDateTime.now()));
    }

    private void failIfStale(Long userId, Long courseId, Long chapterId) {
        recoverStaleRunning();
    }

    public Map<String, Object> get(Long userId, Long id) {
        GenerationTask task = taskMapper.selectById(id);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new IllegalArgumentException("生成任务不存在");
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", task.getId());
        view.put("status", task.getStatus());
        view.put("progress", task.getProgress());
        view.put("knowledgeCount", task.getKnowledgeCount());
        view.put("generatedCount", task.getGeneratedCount());
        view.put("failedCount", task.getFailedCount());
        view.put("message", task.getMessage());
        view.put("createdAt", task.getCreatedAt());
        view.put("updatedAt", task.getUpdatedAt());
        return view;
    }

    private void run(Long taskId, Long userId, Long courseId, Long chapterId, int limit) {
        update(taskId, "RUNNING", 10, 0, 0, 0, "正在整理章节知识点");
        ScheduledFuture<?> beat = heartbeat.scheduleAtFixedRate(
                () -> touch(taskId), 15, 20, TimeUnit.SECONDS);
        try {
            Map<String, Object> result = generateService.generate(userId, courseId, limit, chapterId);
            int knowledge = intValue(result.get("knowledge"));
            int generated = intValue(result.get("questions"));
            int failed = intValue(result.get("failed"));
            Object errors = result.get("errors");
            String message = errors instanceof java.util.List<?> list && !list.isEmpty()
                    ? String.join("；", list.stream().map(String::valueOf).toList())
                    : (generated == 0 ? "没有生成合格题目，请检查知识点质量" : "");
            String status = generated == 0 ? "FAILED" : "SUCCESS";
            if (generated == 0 && (message == null || message.isBlank())) {
                message = "没有生成合格题目，请检查知识点质量";
            }
            update(taskId, status, 100, knowledge, generated, failed, message);
        } catch (Exception e) {
            LOG.warn("异步生成题目失败 taskId={}", taskId, e);
            update(taskId, "FAILED", 100, 0, 0, 0, e.getMessage() == null ? "生成失败" : e.getMessage());
        } finally {
            beat.cancel(false);
        }
    }

    private void touch(Long taskId) {
        try {
            taskMapper.update(null, new UpdateWrapper<GenerationTask>()
                    .eq("id", taskId)
                    .eq("status", "RUNNING")
                    .set("updated_at", LocalDateTime.now()));
        } catch (Exception e) {
            LOG.warn("刷新出题任务心跳失败 taskId={}", taskId, e);
        }
    }

    private void update(Long id, String status, int progress, int knowledge, int generated, int failed, String message) {
        GenerationTask patch = new GenerationTask();
        patch.setId(id);
        patch.setStatus(status);
        patch.setProgress(progress);
        patch.setKnowledgeCount(knowledge);
        patch.setGeneratedCount(generated);
        patch.setFailedCount(failed);
        patch.setMessage(message == null || message.length() <= 500 ? message : message.substring(0, 500));
        patch.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(patch);
    }

    private int intValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }
}

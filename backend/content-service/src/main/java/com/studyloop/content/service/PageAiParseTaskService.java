package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.TaskMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 手动“页面解析”（逐页调多模态模型）的异步任务。
 * <p>
 * 与上传时的 MATERIAL_PARSE（文字层拆页）分开：这个更慢，必须轮询。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class PageAiParseTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(PageAiParseTaskService.class);
    private static final String TYPE = "PAGE_AI_PARSE";

    private final TaskMapper taskMapper;
    private final MaterialParseService parseService;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(50),
            runnable -> {
                Thread thread = new Thread(runnable, "page-ai-parse-task");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public PageAiParseTaskService(TaskMapper taskMapper, MaterialParseService parseService,
                                  ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.parseService = parseService;
        this.objectMapper = objectMapper;
    }

    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void recoverStaleTasks() {
        Task probe = new Task();
        probe.setStatus("FAILED");
        probe.setProgress(100);
        probe.setErrorMsg("服务重启，页面解析任务已中断，请重新发起");
        probe.setUpdatedAt(LocalDateTime.now());
        int recovered = taskMapper.update(probe, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Task>()
                .eq(Task::getType, TYPE)
                .in(Task::getStatus, "PENDING", "RUNNING"));
        if (recovered > 0) {
            LOG.warn("恢复中断的页面解析任务 {} 条", recovered);
        }
    }

    // [注解] @PreDestroy：容器销毁 Bean 前的回调：用于关闭线程池和释放资源，与 @PostConstruct 成对管理后台任务的生命周期，避免进程退出后仍继续写库。
    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public Long start(Long userId, Long materialId) {
        Task active = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, TYPE)
                .in(Task::getStatus, "PENDING", "RUNNING")
                .last("LIMIT 1"));
        if (active != null) {
            return active.getId();
        }

        Task task = new Task();
        task.setUserId(userId);
        task.setMaterialId(materialId);
        task.setType(TYPE);
        task.setStatus("PENDING");
        task.setProgress(0);
        task.setRetryCount(0);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);

        try {
            executor.submit(() -> run(task.getId()));
        } catch (RejectedExecutionException e) {
            task.setStatus("FAILED");
            task.setProgress(100);
            task.setErrorMsg("解析队列已满，请稍后重试");
            task.setUpdatedAt(LocalDateTime.now());
            taskMapper.updateById(task);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "解析队列已满，请稍后重试");
        }
        return task.getId();
    }

    public Map<String, Object> get(Long userId, Long taskId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", task.getId());
        result.put("status", task.getStatus());
        result.put("progress", task.getProgress());
        result.put("error", task.getErrorMsg());
        if (task.getResultJson() != null && !task.getResultJson().isBlank()) {
            try {
                result.put("result", objectMapper.readValue(task.getResultJson(), Map.class));
            } catch (Exception e) {
                result.put("result", task.getResultJson());
            }
        }
        return result;
    }

    private void run(Long taskId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        task.setStatus("RUNNING");
        task.setProgress(10);
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);

        try {
            Map<String, Object> result = parseService.parseMaterial(task.getUserId(), task.getMaterialId());
            task.setStatus("SUCCESS");
            task.setProgress(100);
            task.setResultJson(objectMapper.writeValueAsString(result));
            task.setErrorMsg(null);
        } catch (Exception e) {
            LOG.warn("页面解析失败 taskId={}", taskId, e);
            task.setStatus("FAILED");
            task.setProgress(100);
            String message = e.getMessage() == null ? "页面解析失败" : e.getMessage();
            task.setErrorMsg(message.length() > 250 ? message.substring(0, 250) : message);
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }
}

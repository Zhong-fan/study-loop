package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.TaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 知识点抽取异步任务：接口只负责建任务并立即返回，浏览器轮询状态。
 * 这样 26 页/46 页的 PPT 不会撞上网关 120 秒硬超时。
 */
@Service
public class KnowledgeExtractTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeExtractTaskService.class);

    private final TaskMapper taskMapper;
    private final KnowledgeExtractService extractService;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "knowledge-extract-task");
        thread.setDaemon(true);
        return thread;
    });

    public KnowledgeExtractTaskService(TaskMapper taskMapper, KnowledgeExtractService extractService,
                                       ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.extractService = extractService;
        this.objectMapper = objectMapper;
    }

    public Long start(Long userId, Long courseId, Long chapterId, Long materialId) {
        Task task = new Task();
        task.setUserId(userId);
        task.setMaterialId(materialId);
        task.setType("KNOWLEDGE_EXTRACT");
        task.setStatus("PENDING");
        task.setProgress(0);
        task.setRetryCount(0);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);

        executor.submit(() -> run(task.getId(), userId, courseId, chapterId, materialId));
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

    private void run(Long taskId, Long userId, Long courseId, Long chapterId, Long materialId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        task.setStatus("RUNNING");
        task.setProgress(5);
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);

        try {
            Map<String, Object> result = extractService.extract(userId, courseId, chapterId, materialId);
            task.setStatus("SUCCESS");
            task.setProgress(100);
            task.setResultJson(objectMapper.writeValueAsString(result));
            task.setErrorMsg(null);
        } catch (Exception e) {
            LOG.error("知识点异步抽取失败 taskId={}", taskId, e);
            task.setStatus("FAILED");
            task.setProgress(100);
            String message = e.getMessage() == null ? "抽取失败" : e.getMessage();
            task.setErrorMsg(message.length() > 250 ? message.substring(0, 250) : message);
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }
}

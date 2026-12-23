package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.client.PracticePrepareClient;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import com.studyloop.content.mapper.TaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

/**
 * 知识点抽取异步任务：接口只负责建任务并立即返回，浏览器轮询状态。
 * 这样 26 页/46 页的 PPT 不会撞上网关 120 秒硬超时。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeExtractTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeExtractTaskService.class);

    private final TaskMapper taskMapper;
    private final KnowledgeExtractService extractService;
    private final PracticePrepareClient prepareClient;
    private final KnowledgeMapper knowledgeMapper;
    private final MaterialMapper materialMapper;
    private final MaterialPageMapper materialPageMapper;
    private final KnowledgeConsolidationService consolidationService;
    private final KnowledgeChainService chainService;
    private final TeacherExerciseImportTaskService exerciseImportTaskService;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1000),
            runnable -> {
                Thread thread = new Thread(runnable, "knowledge-extract-task");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public KnowledgeExtractTaskService(TaskMapper taskMapper, KnowledgeExtractService extractService,
                                       ObjectMapper objectMapper, PracticePrepareClient prepareClient,
                                       KnowledgeMapper knowledgeMapper, MaterialMapper materialMapper,
                                       MaterialPageMapper materialPageMapper,
                                       KnowledgeConsolidationService consolidationService,
                          KnowledgeChainService chainService,
                          TeacherExerciseImportTaskService exerciseImportTaskService) {
        this.taskMapper = taskMapper;
        this.extractService = extractService;
        this.objectMapper = objectMapper;
        this.prepareClient = prepareClient;
        this.knowledgeMapper = knowledgeMapper;
        this.materialMapper = materialMapper;
        this.materialPageMapper = materialPageMapper;
        this.consolidationService = consolidationService;
        this.chainService = chainService;
        this.exerciseImportTaskService = exerciseImportTaskService;
    }

    /** 进程重启后，内存里的任务不会恢复；把残留状态改成失败，前端能立即看到 */
    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void recoverStaleTasks() {
        Task probe = new Task();
        probe.setStatus("FAILED");
        probe.setProgress(100);
        probe.setErrorMsg("服务重启，任务已中断，请重新发起");
        probe.setUpdatedAt(LocalDateTime.now());
        int recovered = taskMapper.update(probe, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Task>()
                .eq(Task::getType, "KNOWLEDGE_EXTRACT")
                .in(Task::getStatus, "PENDING", "RUNNING"));
        if (recovered > 0) {
            LOG.warn("恢复中断的知识点抽取任务 {} 条", recovered);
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

    public Long start(Long userId, Long courseId, Long chapterId, Long materialId) {
        // 同一份资料已有在跑的任务就复用，避免重复点击重复消耗 AI
        Task active = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(chapterId != null, Task::getChapterId, chapterId)
                .isNull(chapterId == null, Task::getChapterId)
                .eq(Task::getType, "KNOWLEDGE_EXTRACT")
                .in(Task::getStatus, "PENDING", "RUNNING")
                .last("LIMIT 1"));
        if (active != null) {
            return active.getId();
        }

        Task task = new Task();
        task.setUserId(userId);
        task.setMaterialId(materialId);
        task.setChapterId(chapterId);
        task.setType("KNOWLEDGE_EXTRACT");
        task.setStatus("PENDING");
        task.setProgress(0);
        task.setRetryCount(0);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);

        try {
            executor.submit(() -> run(task.getId(), userId, courseId, chapterId, materialId));
        } catch (RejectedExecutionException e) {
            task.setStatus("FAILED");
            task.setProgress(100);
            task.setErrorMsg("抽取队列已满，请稍后重试");
            task.setUpdatedAt(LocalDateTime.now());
            taskMapper.updateById(task);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "抽取队列已满，请稍后重试");
        }
        return task.getId();
    }

    /**
     * 资料级重抽：一份资料可能被拆到多个章节，不能再只用 material.chapter_id。
     * 找出带正文的页面所在章节逐章建立任务；没有页面归属时用调用方当前章节兜底。
     */
    public List<Long> startForMaterial(Long userId, Long courseId, Long materialId, Long fallbackChapterId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || Integer.valueOf(1).equals(material.getDeleted())
                || !userId.equals(material.getUserId()) || !courseId.equals(material.getCourseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "资料不存在");
        }
        List<MaterialPage> pages = materialPageMapper.selectList(new LambdaQueryWrapper<MaterialPage>()
                .eq(MaterialPage::getMaterialId, materialId)
                .eq(MaterialPage::getUserId, userId));
        if (pages.stream().noneMatch(page -> page.getContent() != null && !page.getContent().isBlank())) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "没有已解析的页面，请先执行页面解析");
        }
        Set<Long> chapterIds = new LinkedHashSet<>();
        for (MaterialPage page : pages) {
            if (page.getChapterId() != null && page.getContent() != null && !page.getContent().isBlank()) {
                chapterIds.add(page.getChapterId());
            }
        }
        if (chapterIds.isEmpty()) {
            Long fallback = fallbackChapterId != null ? fallbackChapterId : material.getChapterId();
            if (fallback != null) {
                chapterIds.add(fallback);
            }
        }
        if (chapterIds.isEmpty()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "资料还没有归属章节，请先在章节页选择章节再抽取");
        }
        List<Long> taskIds = new ArrayList<>();
        for (Long chapterId : chapterIds) {
            taskIds.add(start(userId, courseId, chapterId, materialId));
        }
        return taskIds;
    }

    /** 按资料查最近一次知识点任务，供上传/解析后的前端轮询。 */
    public Map<String, Object> latest(Long userId, Long materialId) {
        Task task = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, "KNOWLEDGE_EXTRACT")
                .orderByDesc(Task::getId)
                .last("LIMIT 1"));
        return task == null ? null : toView(task);
    }

    /** 批量取每份资料最近一次知识点任务，避免资料列表 N+1 请求。 */
    public Map<Long, Map<String, Object>> latestBatch(Long userId, List<Long> materialIds) {
        Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
        if (materialIds == null || materialIds.isEmpty()) {
            return result;
        }
        List<Task> tasks = taskMapper.selectList(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getType, "KNOWLEDGE_EXTRACT")
                .in(Task::getMaterialId, materialIds)
                .orderByDesc(Task::getId));
        for (Task task : tasks) {
            result.putIfAbsent(task.getMaterialId(), toView(task));
        }
        return result;
    }

    public Map<String, Object> get(Long userId, Long taskId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在");
        }
        return toView(task);
    }

    /** 一键重试某门课最近一次知识点抽取失败的资料；没有章节归属的资料跳过。 */
    public Map<String, Object> retryFailed(Long userId, Long courseId) {
        List<Material> materials = materialMapper.selectList(new LambdaQueryWrapper<Material>()
                .eq(Material::getUserId, userId)
                .eq(Material::getCourseId, courseId)
                .eq(Material::getDeleted, 0));
        int retried = 0;
        int skipped = 0;
        for (Material material : materials) {
            Task latest = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                    .eq(Task::getUserId, userId)
                    .eq(Task::getMaterialId, material.getId())
                    .eq(Task::getType, "KNOWLEDGE_EXTRACT")
                    .orderByDesc(Task::getId)
                    .last("LIMIT 1"));
            if (latest == null || !"FAILED".equals(latest.getStatus())) {
                continue;
            }
            Long chapterId = latest.getChapterId() != null ? latest.getChapterId() : material.getChapterId();
            try {
                // 按页面所在章节重抽，避免资料拆到多章后旧任务只重试一个没有页面的章。
                startForMaterial(userId, courseId, material.getId(), chapterId);
                retried++;
            } catch (Exception e) {
                skipped++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("retried", retried);
        result.put("skipped", skipped);
        return result;
    }

    private Map<String, Object> toView(Task task) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", task.getId());
        result.put("materialId", task.getMaterialId());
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
            Map<String, Object> extracted = extractService.extract(userId, courseId, chapterId, materialId);
            Map<String, Object> result = new LinkedHashMap<>(extracted);

            // 上传分析的异步后续：把本章过细的知识点归并成主题，再进入出题准备。
            task.setProgress(70);
            task.setUpdatedAt(LocalDateTime.now());
            taskMapper.updateById(task);
            List<Long> chapters = new ArrayList<>();
            if (chapterId != null) {
                chapters.add(chapterId);
            } else {
                Set<Long> distinct = new LinkedHashSet<>();
                for (Knowledge k : knowledgeMapper.selectList(new LambdaQueryWrapper<Knowledge>()
                        .eq(Knowledge::getUserId, userId)
                        .eq(Knowledge::getMaterialId, materialId)
                        .eq(Knowledge::getDeleted, 0L))) {
                    if (k.getChapterId() != null) distinct.add(k.getChapterId());
                }
                chapters.addAll(distinct);
            }
            List<Map<String, Object>> consolidated = new ArrayList<>();
            for (Long ch : chapters) {
                try {
                    consolidated.add(consolidationService.consolidate(userId, courseId, ch));
                } catch (Exception e) {
                    LOG.warn("上传后主题归并失败 materialId={} chapterId={}: {}", materialId, ch, e.getMessage());
                    consolidated.add(Map.of("chapterId", ch, "error", e.getMessage() == null ? "归并失败" : e.getMessage()));
                }
                try {
                    chainService.consolidate(userId, courseId, ch);
                } catch (Exception e) {
                    LOG.warn("上传后知识串归并失败 materialId={} chapterId={}: {}", materialId, ch, e.getMessage());
                }
            }
            result.put("consolidated", consolidated);
            result.put("chains", "自动归并完成");

            task.setStatus("SUCCESS");
            task.setProgress(100);
            task.setResultJson(objectMapper.writeValueAsString(result));
            task.setErrorMsg(null);
            if (chapterId != null || !chapters.isEmpty()) {
                try {
                    // 学生不点“生成题目”；知识点落库后由系统自动排队出题
                    prepareClient.ensurePlan(userId, courseId);
                } catch (Exception e) {
                    LOG.warn("自动排队出题失败 chapterId={}: {}", chapterId, e.getMessage());
                }
                try {
                    // 老师作业/实验除了知识点，还要保留老师发的原题。
                    exerciseImportTaskService.start(userId, materialId);
                } catch (Exception e) {
                    LOG.warn("自动整理老师作业/实验原题失败 materialId={}: {}", materialId, e.getMessage());
                }
            }
        } catch (Exception e) {
            LOG.error("知识点异步抽取失败 taskId={}", taskId, e);
            task.setStatus("FAILED");
            task.setProgress(100);
            String message = e.getMessage() == null ? "抽取失败" : e.getMessage();
            task.setErrorMsg(message.length() > 250 ? message.substring(0, 250) : message);
            try {
                // 知识点失败也不能丢老师发的作业/实验原题；晚一点再整理原题。
                exerciseImportTaskService.start(task.getUserId(), task.getMaterialId());
            } catch (Exception ignored) {
                // 原题任务本身会记录失败；这里不覆盖知识点错误信息
            }
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }
}

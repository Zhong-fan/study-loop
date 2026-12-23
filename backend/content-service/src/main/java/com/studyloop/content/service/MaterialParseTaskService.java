package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.TaskMapper;
import com.studyloop.content.storage.FileStorage;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 资料文字层解析任务：上传接口只落文件、建任务并立即返回，PDF/PPT 在后台拆页。
 * <p>
 * 这是“上传后解析”的异步版本；知识点抽取有独立的 task 类型。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialParseTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(MaterialParseTaskService.class);

    private final TaskMapper taskMapper;
    private final MaterialMapper materialMapper;
    private final MaterialPageService pageService;
    private final FileStorage fileStorage;
    private final KnowledgeExtractTaskService knowledgeTaskService;
    private final MaterialParseService parseService;
    private final MaterialOrganizeService organizeService;
    private final TeacherExerciseImportTaskService exerciseImportTaskService;
    private final ExecutorService executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(500),
            runnable -> {
                Thread thread = new Thread(runnable, "material-parse-task");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public MaterialParseTaskService(TaskMapper taskMapper, MaterialMapper materialMapper,
                                    MaterialPageService pageService, FileStorage fileStorage,
                                    KnowledgeExtractTaskService knowledgeTaskService,
                                    MaterialParseService parseService,
                                    MaterialOrganizeService organizeService,
                                    TeacherExerciseImportTaskService exerciseImportTaskService) {
        this.taskMapper = taskMapper;
        this.materialMapper = materialMapper;
        this.pageService = pageService;
        this.fileStorage = fileStorage;
        this.knowledgeTaskService = knowledgeTaskService;
        this.parseService = parseService;
        this.organizeService = organizeService;
        this.exerciseImportTaskService = exerciseImportTaskService;
    }

    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void recoverStaleTasks() {
        Task probe = new Task();
        probe.setStatus("FAILED");
        probe.setProgress(100);
        probe.setErrorMsg("服务重启，解析任务已中断，请重新上传或点解析");
        probe.setUpdatedAt(LocalDateTime.now());
        int recovered = taskMapper.update(probe, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Task>()
                .eq(Task::getType, "MATERIAL_PARSE")
                .in(Task::getStatus, "PENDING", "RUNNING"));
        if (recovered > 0) {
            LOG.warn("恢复中断的资料解析任务 {} 条", recovered);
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

    /** 同一份资料已有活跃任务就复用；队列满时落一条 FAILED 任务，不阻断上传。 */
    public Long start(Long userId, Long materialId) {
        Task active = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, "MATERIAL_PARSE")
                .in(Task::getStatus, "PENDING", "RUNNING")
                .last("LIMIT 1"));
        if (active != null) {
            return active.getId();
        }

        Task task = new Task();
        task.setUserId(userId);
        task.setMaterialId(materialId);
        task.setType("MATERIAL_PARSE");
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
        }
        return task.getId();
    }

    /** 上传接口拿不到 taskId，按资料查最近一次解析状态。 */
    public Map<String, Object> latest(Long userId, Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())) {
            throw new com.studyloop.common.exception.BizException(
                    com.studyloop.common.result.ErrorCode.NOT_FOUND, "资料不存在");
        }
        Task task = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, "MATERIAL_PARSE")
                .orderByDesc(Task::getId)
                .last("LIMIT 1"));

        Map<String, Object> result = new LinkedHashMap<>();
        if (task == null) {
            result.put("status", "NONE");
            result.put("progress", 0);
            return result;
        }
        result.put("id", task.getId());
        result.put("status", task.getStatus());
        result.put("progress", task.getProgress());
        result.put("error", task.getErrorMsg());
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
            Material material = materialMapper.selectById(task.getMaterialId());
            if (material == null || material.getDeleted() == 1) {
                throw new IllegalStateException("资料已删除");
            }
            try (InputStream in = fileStorage.open(material.getFileKey())) {
                String fileType = material.getFileType();
                if ("png".equalsIgnoreCase(fileType) || "jpg".equalsIgnoreCase(fileType)
                        || "jpeg".equalsIgnoreCase(fileType) || "webp".equalsIgnoreCase(fileType)) {
                    // 图片没有文字层，直接走多模态视觉解析
                    parseService.parseMaterial(material.getUserId(), material.getId());
                } else if ("pdf".equalsIgnoreCase(fileType)) {
                    int pages = pageService.parsePdf(material.getId(), material.getUserId(), in);
                    if (pages == 0) {
                        // 扫描版 PDF：文字层为空，降级为逐页视觉解析
                        parseService.parseMaterial(material.getUserId(), material.getId());
                    }
                } else if ("doc".equalsIgnoreCase(fileType) || "docx".equalsIgnoreCase(fileType)) {
                    pageService.parseDocx(material.getId(), material.getUserId(), in);
                } else if ("txt".equalsIgnoreCase(fileType) || "md".equalsIgnoreCase(fileType)) {
                    pageService.parseText(material.getId(), material.getUserId(), in);
                } else {
                    int pages = pageService.parsePpt(material.getId(), material.getUserId(), in, fileType);
                    if (pages == 0 && "pptx".equalsIgnoreCase(fileType)) {
                        // 图片型 PPT 没有文字层，逐页渲染后走视觉模型
                        parseService.parsePptVision(material.getUserId(), material.getId());
                    }
                }
            }
            long pageCount = pageService.countByMaterial(material.getUserId(), material.getId());
            if (pageCount == 0) {
                throw new IllegalStateException("没有解析出任何页面，请检查文件是否有文字层，或转换为 PDF/图片后重新上传");
            }
            // 解析后自动识别类型/章节：未选分类交给 AI；一份 PPT/课件只对应一章，不再按页内小标题拆章；
            // 复习提纲不新增章节，优先复用页面已归属的课本章。学生不需要预先熟悉或选择章节。
            List<Long> chapterIds = organizeService.organize(material.getUserId(), material.getId());
            for (Long chapterId : chapterIds) {
                try {
                    knowledgeTaskService.start(material.getUserId(), material.getCourseId(),
                            chapterId, material.getId());
                } catch (Exception e) {
                    LOG.warn("自动创建知识点任务失败 materialId={}", material.getId(), e);
                }
            }
            if (chapterIds.isEmpty()) {
                try {
                    // 没有章节/知识点任务时，也要保留老师作业/实验原题。
                    exerciseImportTaskService.start(material.getUserId(), material.getId());
                } catch (Exception e) {
                    LOG.warn("自动保留老师作业/实验原题失败 materialId={}: {}", material.getId(), e.getMessage());
                }
            }
            task.setStatus("SUCCESS");
            task.setProgress(100);
            task.setErrorMsg(null);
        } catch (Exception e) {
            LOG.warn("资料异步解析失败 taskId={}", taskId, e);
            task.setStatus("FAILED");
            task.setProgress(100);
            String message = e.getMessage() == null ? "解析失败" : e.getMessage();
            task.setErrorMsg(message.length() > 250 ? message.substring(0, 250) : message);
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }
}

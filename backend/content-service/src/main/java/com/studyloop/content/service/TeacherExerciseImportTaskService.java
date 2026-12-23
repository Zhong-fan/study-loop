package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.RealExam;
import com.studyloop.content.entity.RealExamImport;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.RealExamImportMapper;
import com.studyloop.content.mapper.RealExamMapper;
import com.studyloop.content.mapper.TaskMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 老师布置的作业/实验：保留老师发的原题，自动整理为可练习的现成题目集。
 * 原题和知识点抽取可以同时存在，但原题不能由 AI 改写或凭空生成。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class TeacherExerciseImportTaskService {

    private static final Logger LOG = LoggerFactory.getLogger(TeacherExerciseImportTaskService.class);
    private static final String TASK_TYPE = "EXERCISE_IMPORT";

    private final TaskMapper taskMapper;
    private final MaterialMapper materialMapper;
    private final RealExamMapper examMapper;
    private final RealExamImportMapper importMapper;
    private final ExamService examService;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(200),
            runnable -> {
                Thread thread = new Thread(runnable, "teacher-exercise-import");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public TeacherExerciseImportTaskService(TaskMapper taskMapper, MaterialMapper materialMapper,
                                            RealExamMapper examMapper, RealExamImportMapper importMapper,
                                            ExamService examService, ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.materialMapper = materialMapper;
        this.examMapper = examMapper;
        this.importMapper = importMapper;
        this.examService = examService;
        this.objectMapper = objectMapper;
    }

    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void recoverStaleTasks() {
        Task probe = new Task();
        probe.setStatus("FAILED");
        probe.setProgress(100);
        probe.setErrorMsg("服务重启，原题抽取任务已中断，可稍后重新抽取");
        probe.setUpdatedAt(LocalDateTime.now());
        int recovered = taskMapper.update(probe, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Task>()
                .eq(Task::getType, TASK_TYPE)
                .in(Task::getStatus, "PENDING", "RUNNING"));
        if (recovered > 0) {
            LOG.warn("恢复中断的老师作业/实验题目集任务 {} 条", recovered);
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

    /** 相同资料只自动抽一次原题；失败后下一次知识点抽取成功时可以重试。 */
    public Long start(Long userId, Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || Integer.valueOf(1).equals(material.getDeleted())
                || !userId.equals(material.getUserId())) {
            return null;
        }
        String sourceType = material.getSourceType() == null ? "" : material.getSourceType().toUpperCase();
        if (!"ASSIGNMENT".equals(sourceType) && !"LAB".equals(sourceType)) {
            return null;
        }
        boolean teacher = "TEACHER".equalsIgnoreCase(material.getSourceScope())
                || (material.getSourceScope() == null && Integer.valueOf(1).equals(material.getTeacherProvided()));
        if (!teacher) {
            return null;
        }

        Task done = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, TASK_TYPE)
                .eq(Task::getStatus, "SUCCESS")
                .orderByDesc(Task::getId)
                .last("LIMIT 1"));
        if (done != null) {
            return done.getId();
        }
        Task active = taskMapper.selectOne(new LambdaQueryWrapper<Task>()
                .eq(Task::getUserId, userId)
                .eq(Task::getMaterialId, materialId)
                .eq(Task::getType, TASK_TYPE)
                .in(Task::getStatus, "PENDING", "RUNNING")
                .orderByDesc(Task::getId)
                .last("LIMIT 1"));
        if (active != null) {
            return active.getId();
        }

        Task task = new Task();
        task.setUserId(userId);
        task.setMaterialId(materialId);
        task.setType(TASK_TYPE);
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
            task.setErrorMsg("原题抽取队列已满，请稍后重试");
            task.setUpdatedAt(LocalDateTime.now());
            taskMapper.updateById(task);
        }
        return task.getId();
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
            if (material == null || Integer.valueOf(1).equals(material.getDeleted())) {
                throw new IllegalStateException("资料已删除");
            }
            String sourceType = material.getSourceType() == null ? "" : material.getSourceType().toUpperCase();
            String sourceKind = "LAB".equals(sourceType) ? "TEACHER_LAB" : "TEACHER_ASSIGNMENT";

            RealExam exam = examMapper.selectOne(new LambdaQueryWrapper<RealExam>()
                    .eq(RealExam::getMaterialId, material.getId())
                    .eq(RealExam::getCreatedBy, material.getUserId())
                    .eq(RealExam::getDeleted, 0)
                    .orderByAsc(RealExam::getId)
                    .last("LIMIT 1"));
            if (exam == null) {
                exam = new RealExam();
                exam.setCourseId(material.getCourseId());
                exam.setTitle(material.getTitle());
                exam.setSourceKind(sourceKind);
                exam.setMaterialId(material.getId());
                exam.setCreatedBy(material.getUserId());
                exam.setCreatedAt(LocalDateTime.now());
                exam.setDeleted(0);
                examMapper.insert(exam);
            } else if ("OTHER_EXAM".equalsIgnoreCase(exam.getSourceKind())) {
                // 用户先手工建卷、后自动识别为老师资料时，补正来源类型。
                exam.setSourceKind(sourceKind);
                examMapper.updateById(exam);
            }

            long importedBefore = importMapper.selectCount(new LambdaQueryWrapper<RealExamImport>()
                    .eq(RealExamImport::getExamId, exam.getId())
                    .eq(RealExamImport::getMaterialId, material.getId()));
            Map<String, Object> result;
            if (importedBefore > 0) {
                result = Map.of("imported", 0, "skipped", 0, "examId", exam.getId(),
                        "message", "这份作业/实验的原题已经抽取过");
            } else {
                result = examService.importItems(material.getUserId(), exam.getId(), material.getId());
            }
            task.setStatus("SUCCESS");
            task.setProgress(100);
            task.setResultJson(objectMapper.writeValueAsString(result));
            task.setErrorMsg(null);
        } catch (Exception e) {
            LOG.warn("老师作业/实验原题抽取失败 taskId={}: {}", taskId, e.getMessage());
            task.setStatus("FAILED");
            task.setProgress(100);
            String message = e.getMessage() == null ? "原题抽取失败" : e.getMessage();
            task.setErrorMsg(message.length() > 250 ? message.substring(0, 250) : message);
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }
}

package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.result.Result;
import com.studyloop.contract.ChapterSummary;
import com.studyloop.contract.KnowledgeSummary;
import com.studyloop.practice.client.ContentChapterClient;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.entity.GenerationPlan;
import com.studyloop.practice.entity.GenerationTask;
import com.studyloop.practice.mapper.GenerationPlanMapper;
import com.studyloop.practice.mapper.GenerationTaskMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * 课程级题目准备计划。
 * <p>
 * 一门课只维护一个计划，章节是独立 checkpoint：某章成功后立即可练习，
 * 服务重启后只续跑未成功的章节，不重跑整门课。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class CourseGeneratePlanService {

    private static final Logger LOG = LoggerFactory.getLogger(CourseGeneratePlanService.class);

    private final GenerationPlanMapper planMapper;
    private final GenerationTaskMapper taskMapper;
    private final QuestionGenerateService generateService;
    private final ContentKnowledgeClient knowledgeClient;
    private final ContentChapterClient chapterClient;
    private final Set<Long> runningPlans = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "course-generate-plan");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService chapterExecutor = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "course-generate-chapter");
        thread.setDaemon(true);
        return thread;
    });

    public CourseGeneratePlanService(GenerationPlanMapper planMapper,
                                      GenerationTaskMapper taskMapper,
                                      QuestionGenerateService generateService,
                                      ContentKnowledgeClient knowledgeClient,
                                      ContentChapterClient chapterClient) {
        this.planMapper = planMapper;
        this.taskMapper = taskMapper;
        this.generateService = generateService;
        this.knowledgeClient = knowledgeClient;
        this.chapterClient = chapterClient;
    }

    // [注解] @PostConstruct：Bean 初始化回调：依赖注入完成后、对外提供服务前执行，用于启动后台线程池或恢复中断的任务；它不是 HTTP 请求入口。
    @PostConstruct
    public void recoverInterruptedPlans() {
        try {
            GenerationTask taskPatch = new GenerationTask();
            taskPatch.setStatus("PENDING");
            taskPatch.setUpdatedAt(LocalDateTime.now());
            taskMapper.update(taskPatch, new QueryWrapper<GenerationTask>()
                    .eq("status", "RUNNING")
                    .isNotNull("plan_id"));

            GenerationPlan planPatch = new GenerationPlan();
            planPatch.setStatus("PENDING");
            planPatch.setUpdatedAt(LocalDateTime.now());
            planMapper.update(planPatch, new QueryWrapper<GenerationPlan>().eq("status", "RUNNING"));

            // 部分覆盖的章节也允许在重启后继续补，不再永久停在 FAILED。
            taskMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<GenerationTask>()
                    .isNotNull("plan_id")
                    .eq("status", "FAILED")
                    .lt("attempts", 5)
                    .set("status", "PENDING")
                    .set("message", "部分主题未覆盖，重新补题")
                    .set("updated_at", LocalDateTime.now()));

            for (GenerationPlan plan : planMapper.selectList(new QueryWrapper<GenerationPlan>()
                    .eq("status", "PENDING"))) {
                submit(plan.getId());
            }
        } catch (Exception e) {
            LOG.warn("恢复课程出题计划失败: {}", e.getMessage());
        }
    }

    // [注解] @PreDestroy：容器销毁 Bean 前的回调：用于关闭线程池和释放资源，与 @PostConstruct 成对管理后台任务的生命周期，避免进程退出后仍继续写库。
    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
        chapterExecutor.shutdownNow();
    }

    /**
     * 幂等：有未完成计划就复用/补章；没有就新建。知识点变化会把对应章重置。
     */
    public synchronized Long ensurePlan(Long userId, Long courseId) {
        TeacherScope scope = teacherScope(userId, courseId);
        List<KnowledgeSummary> knowledge = data(knowledgeClient.byCourse(userId, courseId));
        if (!scope.scoped()) {
            GenerationPlan latest = planMapper.selectOne(new QueryWrapper<GenerationPlan>()
                    .eq("user_id", userId)
                    .eq("course_id", courseId)
                    .orderByDesc("id")
                    .last("LIMIT 1"));
            if (scope.lookupFailed()) {
                LOG.warn("读取老师范围暂时失败，保留现有计划不撤销 courseId={}", courseId);
                return latest == null ? null : latest.getId();
            }
            if (latest != null) {
                markUnavailable(latest, scope.hasTeacherScope()
                        ? "老师资料已确认，正在等待知识点抽取和归并，完成后自动重排题目"
                        : "还没有确认老师提供的资料，暂不自动生成题目");
            }
            LOG.info("课程 {} 当前不能自动生成题目：hasTeacherScope={} knowledge={} chapters={}",
                    courseId, scope.hasTeacherScope(), scope.knowledgeIds().size(), scope.chapterIds().size());
            return null;
        }
        knowledge = knowledge.stream()
                .filter(k -> scope.knowledgeIds().contains(k.id()))
                .toList();
        Map<Long, List<KnowledgeSummary>> byChapter = new LinkedHashMap<>();
        for (KnowledgeSummary item : knowledge) {
            if (item.chapterId() != null) {
                byChapter.computeIfAbsent(item.chapterId(), key -> new ArrayList<>()).add(item);
            }
        }
        if (byChapter.isEmpty()) {
            return null;
        }
        Map<Long, String> titles = chapterTitles(userId, courseId);

        GenerationPlan plan = planMapper.selectOne(new QueryWrapper<GenerationPlan>()
                .eq("user_id", userId)
                .eq("course_id", courseId)
                .orderByDesc("id")
                .last("LIMIT 1"));
        if (plan == null) {
            plan = new GenerationPlan();
            plan.setUserId(userId);
            plan.setCourseId(courseId);
            plan.setStatus("PENDING");
            plan.setCreatedAt(LocalDateTime.now());
            plan.setUpdatedAt(LocalDateTime.now());
            plan.setMessage("等待开始准备");
            planMapper.insert(plan);
        }

        Map<Long, GenerationTask> existing = taskMapper.selectList(new QueryWrapper<GenerationTask>()
                        .eq("plan_id", plan.getId()))
                .stream()
                .filter(task -> task.getChapterId() != null)
                .collect(Collectors.toMap(GenerationTask::getChapterId, task -> task, (a, b) -> a));

        for (Map.Entry<Long, List<KnowledgeSummary>> entry : byChapter.entrySet()) {
            Long chapterId = entry.getKey();
            // 老师范围与旧的全章/大纲模式结果不能混用：指纹带 T 标记，让老任务按老师范围重新准备。
            String fingerprint = fingerprint(entry.getValue(), scope.scoped());
            GenerationTask task = existing.get(chapterId);
            if (task == null) {
                task = new GenerationTask();
                task.setPlanId(plan.getId());
                task.setUserId(userId);
                task.setCourseId(courseId);
                task.setChapterId(chapterId);
                task.setChapterTitle(titles.getOrDefault(chapterId, "章节 " + chapterId));
                task.setFingerprint(fingerprint);
                task.setStatus("PENDING");
                task.setProgress(0);
                task.setAttempts(0);
                task.setKnowledgeCount(entry.getValue().size());
                task.setGeneratedCount(0);
                task.setFailedCount(0);
                task.setCreatedAt(LocalDateTime.now());
                task.setUpdatedAt(LocalDateTime.now());
                taskMapper.insert(task);
            } else if (!fingerprint.equals(task.getFingerprint())) {
                // 知识点变了，只让这一章失效，其他章不受影响
                task.setStatus("PENDING");
                task.setFingerprint(fingerprint);
                task.setKnowledgeCount(entry.getValue().size());
                task.setGeneratedCount(0);
                task.setFailedCount(0);
                task.setMessage("知识点已变化，重新准备");
                task.setUpdatedAt(LocalDateTime.now());
                taskMapper.updateById(task);
            } else if ("FAILED".equals(task.getStatus()) && safeAttempts(task) < 3) {
                task.setStatus("PENDING");
                task.setMessage("上次中断，继续准备");
                task.setUpdatedAt(LocalDateTime.now());
                taskMapper.updateById(task);
            }
        }

        refreshPlanCounts(plan);
        GenerationPlan latest = planMapper.selectById(plan.getId());
        // 计划成功后仍可能因为新资料/新章节追加 PENDING 任务；只看计划状态会漏掉这些任务。
        QueryWrapper<GenerationTask> pendingQuery = new QueryWrapper<GenerationTask>()
                .eq("plan_id", latest.getId())
                .in("status", "PENDING", "STALE");
        if (scope.scoped()) {
            pendingQuery.in("chapter_id", scope.chapterIds());
        }
        long pendingTasks = taskMapper.selectCount(pendingQuery);
        if (pendingTasks > 0 || !"SUCCESS".equals(latest.getStatus())) {
            latest.setStatus("PENDING");
            latest.setUpdatedAt(LocalDateTime.now());
            planMapper.updateById(latest);
            submit(latest.getId());
        }
        return latest.getId();
    }

    public Map<String, Object> latest(Long userId, Long courseId) {
        GenerationPlan plan = planMapper.selectOne(new QueryWrapper<GenerationPlan>()
                .eq("user_id", userId)
                .eq("course_id", courseId)
                .orderByDesc("id")
                .last("LIMIT 1"));
        return plan == null ? null : view(plan);
    }

    public Map<String, Object> view(Long userId, Long planId) {
        GenerationPlan plan = requirePlan(userId, planId);
        return view(plan);
    }

    /** 用户手动“继续准备”只重试未完成/失败章节，不重跑成功章节。 */
    public synchronized Long resume(Long userId, Long planId) {
        GenerationPlan plan = requirePlan(userId, planId);
        TeacherScope scope = teacherScope(userId, plan.getCourseId());
        List<GenerationTask> tasks = taskMapper.selectList(new QueryWrapper<GenerationTask>()
                .eq("plan_id", planId));
        for (GenerationTask task : tasks) {
            if (scope.scoped() && (task.getChapterId() == null || !scope.chapterIds().contains(task.getChapterId()))) {
                continue;
            }
            if (!"SUCCESS".equals(task.getStatus())) {
                task.setStatus("PENDING");
                task.setMessage("继续准备");
                task.setUpdatedAt(LocalDateTime.now());
                taskMapper.updateById(task);
            }
        }
        plan.setStatus("PENDING");
        plan.setMessage("继续准备未完成章节");
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        submit(plan.getId());
        return plan.getId();
    }

    private void submit(Long planId) {
        if (!runningPlans.add(planId)) {
            return;
        }
        executor.submit(() -> runPlan(planId));
    }

    private void runPlan(Long planId) {
        try {
            while (true) {
                List<GenerationTask> tasks = taskMapper.selectList(new QueryWrapper<GenerationTask>()
                        .eq("plan_id", planId)
                        .in("status", "PENDING", "STALE")
                        .orderByDesc("id"));
                GenerationPlan plan = planMapper.selectById(planId);
                if (plan == null) {
                    return;
                }
                TeacherScope scope = teacherScope(plan.getUserId(), plan.getCourseId());
                if (!scope.scoped() && scope.lookupFailed()) {
                    // 服务启动/依赖暂不可用时不能把计划误判为“没有老师资料”。
                    plan.setStatus("RUNNING");
                    plan.setMessage("读取老师范围暂时失败，稍后自动重试");
                    plan.setUpdatedAt(LocalDateTime.now());
                    planMapper.updateById(plan);
                    scheduleRetry(planId);
                    return;
                }
                if (!scope.scoped()) {
                    plan.setStatus("FAILED");
                    plan.setMessage(scope.hasTeacherScope()
                            ? "老师资料已确认，正在等待知识点抽取和归并，完成后自动重排题目"
                            : "还没有确认老师提供的资料，暂不自动生成题目");
                    plan.setTotalChapters(0);
                    plan.setDoneChapters(0);
                    plan.setFailedChapters(0);
                    plan.setUpdatedAt(LocalDateTime.now());
                    planMapper.updateById(plan);
                    return;
                }
                List<Long> chapterOrder = scope.priorityChapterIds();
                tasks = tasks.stream()
                        .filter(task -> task.getChapterId() != null && scope.chapterIds().contains(task.getChapterId()))
                        .sorted(Comparator.comparingInt(task -> {
                            int index = chapterOrder.indexOf(task.getChapterId());
                            return index < 0 ? Integer.MAX_VALUE : index;
                        }))
                        .toList();
                if (tasks.isEmpty()) {
                    break;
                }
                plan.setStatus("RUNNING");
                plan.setUpdatedAt(LocalDateTime.now());
                planMapper.updateById(plan);

                // 每次并行 2 个章节任务；一个章节卡住不再阻塞其他章节。
                List<GenerationTask> batch = tasks.stream()
                        .filter(task -> task.getChapterId() != null)
                        .limit(2)
                        .toList();
                if (batch.isEmpty()) {
                    break;
                }
                List<CompletableFuture<Void>> futures = new ArrayList<>();
                for (GenerationTask task : batch) {
                    futures.add(CompletableFuture.runAsync(() -> runChapterTask(task), chapterExecutor));
                }
                CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
                refreshPlanCounts(plan);
            }
            finishPlan(planId);
        } catch (Exception e) {
            LOG.error("课程出题计划执行失败 planId={}", planId, e);
        } finally {
            runningPlans.remove(planId);
            GenerationPlan plan = planMapper.selectById(planId);
            if (plan != null && "PENDING".equals(plan.getStatus())) {
                // ensure 在运行期间追加了新章：再拉一次
                submit(planId);
            }
        }
    }

    private void runChapterTask(GenerationTask task) {
        task.setStatus("RUNNING");
        task.setAttempts(safeAttempts(task) + 1);
        task.setProgress(10);
        task.setMessage("正在准备本章题目");
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
        try {
            Map<String, Object> result = generateService.generate(
                    task.getUserId(), task.getCourseId(), 0, task.getChapterId());
            task.setProgress(100);
            task.setKnowledgeCount(intValue(result.get("knowledge"), zero(task.getKnowledgeCount())));
            task.setGeneratedCount(intValue(result.get("questions"), 0));
            task.setFailedCount(intValue(result.get("failed"), 0));
            Object errors = result.get("errors");
            String firstError = errors instanceof List<?> list && !list.isEmpty()
                    ? String.valueOf(list.get(0)) : "";
            task.setMessage(errors instanceof List<?> list && !list.isEmpty()
                    ? String.join("；", list.stream().map(String::valueOf).toList())
                    : (task.getGeneratedCount() == 0 ? "没有生成合格题目" : ""));
            if (result.containsKey("teacherTotal")) {
                // 有老师范围时按老师知识点逐点覆盖，不再以主题/知识串覆盖率判断完成。
                int total = intValue(result.get("teacherTotal"), 0);
                int covered = intValue(result.get("covered"), 0);
                boolean complete = total > 0 && covered >= total;
                boolean retryable = !complete && safeAttempts(task) < 5;
                task.setKnowledgeCount(total);
                task.setStatus(complete ? "SUCCESS" : (retryable ? "PENDING" : "FAILED"));
                if (complete) {
                    task.setFailedCount(0);
                    task.setMessage("老师内容知识点已覆盖");
                } else {
                    task.setFailedCount(Math.max(1, task.getFailedCount()));
                    String reason = "老师内容知识点尚未全部覆盖";
                    task.setMessage((retryable ? reason + "，自动重试：" : reason + "：")
                            + "已覆盖 " + covered + " / " + total
                            + (firstError.isBlank() ? "" : "；" + firstError));
                }
            } else {
                int topicCount = intValue(result.get("topics"), 0);
                int generated = task.getGeneratedCount();
                int covered = intValue(result.get("covered"), 0);
                int chainTotal = intValue(result.get("chains"), 0);
                int chainCovered = intValue(result.get("chainCovered"), 0);
                boolean topicsDone = topicCount == 0 || covered >= topicCount;
                boolean chainsDone = chainTotal == 0 || chainCovered >= chainTotal;
                boolean hasCoverageTargets = topicCount > 0 || chainTotal > 0;
                // 已有题覆盖全所有主题/知识串时，本次重复补题即使没有新增题，也说明本章已准备好。
                boolean complete = topicsDone && chainsDone && (generated > 0 || hasCoverageTargets);
                boolean retryable = !complete && safeAttempts(task) < 5;
                task.setStatus(complete ? "SUCCESS" : (retryable ? "PENDING" : "FAILED"));
                if (!complete) {
                    task.setFailedCount(Math.max(1, task.getFailedCount()));
                    String reason = topicsDone && chainsDone ? "本次没有生成新题" : "主题尚未全部覆盖";
                    task.setMessage((retryable ? reason + "，自动重试：" : reason + "：")
                            + "已覆盖 " + covered + " / " + topicCount + " 个主题，链 "
                            + chainCovered + " / " + chainTotal
                            + (firstError.isBlank() ? "" : "；" + firstError));
                }
            }
        } catch (Exception e) {
            LOG.warn("章节出题失败 planId={} chapterId={}", task.getPlanId(), task.getChapterId(), e);
            task.setStatus("FAILED");
            task.setProgress(100);
            task.setFailedCount(1);
            String message = e.getMessage() == null ? "生成失败" : e.getMessage();
            task.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        }
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
    }

    private void finishPlan(Long planId) {
        GenerationPlan plan = planMapper.selectById(planId);
        if (plan == null) {
            return;
        }
        TeacherScope scope = teacherScope(plan.getUserId(), plan.getCourseId());
        if (!scope.scoped() && scope.lookupFailed()) {
            plan.setStatus("RUNNING");
            plan.setMessage("读取老师范围暂时失败，稍后自动重试");
            plan.setUpdatedAt(LocalDateTime.now());
            planMapper.updateById(plan);
            scheduleRetry(planId);
            return;
        }
        if (!scope.scoped()) {
            markUnavailable(plan, scope.hasTeacherScope()
                    ? "老师资料已确认，正在等待知识点抽取和归并，完成后自动重排题目"
                    : "还没有确认老师提供的资料，暂不自动生成题目");
            return;
        }
        ChapterStats stats = refreshPlanCounts(plan);
        if (stats.pending() > 0) {
            plan.setStatus("PENDING");
        } else if (stats.failed() > 0) {
            plan.setStatus(stats.done() > 0 ? "PARTIAL" : "FAILED");
            plan.setMessage(scope.scoped()
                    ? "老师内容范围还有章节未完成出题，可稍后继续准备"
                    : "部分章节出题失败，可稍后继续准备");
        } else if (stats.missing() > 0) {
            plan.setStatus("PARTIAL");
            plan.setMessage("部分章节还没有知识点，补全后再生成题目");
        } else {
            plan.setStatus("SUCCESS");
            plan.setMessage(scope.scoped() ? "老师内容已准备好" : "全部章节已准备好");
        }
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /**
     * 准备进度以课程真实章节为分母。没有知识点的章节没有生成任务，不能从分母里消失，
     * 否则会出现“4/4 全部准备好”但课程实际有 7 章以上的误导状态。
     */
    private ChapterStats refreshPlanCounts(GenerationPlan plan) {
        List<GenerationTask> tasks = taskMapper.selectList(new QueryWrapper<GenerationTask>()
                .eq("plan_id", plan.getId()));
        ChapterStats stats = chapterStats(plan, tasks);
        plan.setTotalChapters(stats.total());
        plan.setDoneChapters(stats.done());
        plan.setFailedChapters(stats.failed());
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        return stats;
    }

    private ChapterStats chapterStats(GenerationPlan plan, List<GenerationTask> tasks) {
        TeacherScope scope = teacherScope(plan.getUserId(), plan.getCourseId());
        if (!scope.scoped()) {
            return new ChapterStats(0, 0, 0, 0, 0, false);
        }
        Map<Long, String> chapters = tryChapterTitles(plan.getUserId(), plan.getCourseId());
        if (scope.scoped()) {
            if (chapters != null) {
                Set<Long> scopeChapters = scope.chapterIds();
                Map<Long, String> scoped = new LinkedHashMap<>();
                for (Map.Entry<Long, String> entry : chapters.entrySet()) {
                    if (scopeChapters.contains(entry.getKey())) {
                        scoped.put(entry.getKey(), entry.getValue());
                    }
                }
                chapters = scoped;
            }
            Set<Long> scopeChapters = scope.chapterIds();
            tasks = tasks.stream()
                    .filter(task -> task.getChapterId() != null && scopeChapters.contains(task.getChapterId()))
                    .toList();
        }
        if (chapters == null) {
            int done = (int) tasks.stream().filter(t -> "SUCCESS".equals(t.getStatus())).count();
            int failed = (int) tasks.stream().filter(t -> "FAILED".equals(t.getStatus())).count();
            int pending = (int) tasks.stream().filter(t -> Set.of("PENDING", "RUNNING", "STALE").contains(t.getStatus())).count();
            return new ChapterStats(tasks.size(), done, failed, pending, 0, false);
        }
        Set<Long> chapterIds = chapters.keySet();
        Set<Long> taskChapterIds = tasks.stream()
                .map(GenerationTask::getChapterId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        int done = (int) tasks.stream().filter(t -> chapterIds.contains(t.getChapterId()) && "SUCCESS".equals(t.getStatus())).count();
        int failed = (int) tasks.stream().filter(t -> chapterIds.contains(t.getChapterId()) && "FAILED".equals(t.getStatus())).count();
        int pending = (int) tasks.stream().filter(t -> chapterIds.contains(t.getChapterId())
                && Set.of("PENDING", "RUNNING", "STALE").contains(t.getStatus())).count();
        int missing = (int) chapterIds.stream().filter(id -> !taskChapterIds.contains(id)).count();
        return new ChapterStats(chapters.size(), done, failed, pending, missing, true);
    }

    private GenerationPlan requirePlan(Long userId, Long planId) {
        GenerationPlan plan = planMapper.selectById(planId);
        if (plan == null || !userId.equals(plan.getUserId())) {
            throw new IllegalArgumentException("计划不存在");
        }
        return plan;
    }

    private Map<String, Object> view(GenerationPlan plan) {
        TeacherScope scope = teacherScope(plan.getUserId(), plan.getCourseId());
        if (!scope.scoped()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", plan.getId());
            result.put("courseId", plan.getCourseId());
            result.put("status", scope.lookupFailed() ? plan.getStatus() : "FAILED");
            result.put("totalChapters", 0);
            result.put("doneChapters", 0);
            result.put("failedChapters", 0);
            result.put("pendingChapters", 0);
            result.put("missingChapters", 0);
            result.put("message", scope.lookupFailed()
                    ? (plan.getMessage() == null ? "读取老师范围暂时失败，请稍后刷新" : plan.getMessage())
                    : (scope.hasTeacherScope()
                    ? "老师资料已确认，正在等待知识点抽取和归并，完成后自动重排题目"
                    : "还没有确认老师提供的资料，暂不自动生成题目"));
            result.put("chapters", List.of());
            return result;
        }
        List<GenerationTask> tasks = taskMapper.selectList(new QueryWrapper<GenerationTask>()
                .eq("plan_id", plan.getId())
                .orderByAsc("id"));
        tasks = tasks.stream()
                .filter(task -> task.getChapterId() != null && scope.chapterIds().contains(task.getChapterId()))
                .toList();
        ChapterStats stats = chapterStats(plan, tasks);
        String status = plan.getStatus();
        if (stats.resolved()) {
            if (stats.pending() > 0) {
                status = "PENDING";
            } else if (stats.failed() > 0) {
                status = stats.done() > 0 ? "PARTIAL" : "FAILED";
            } else if (stats.missing() > 0) {
                status = "PARTIAL";
            } else if (stats.total() > 0 && stats.done() == stats.total()) {
                status = "SUCCESS";
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", plan.getId());
        result.put("courseId", plan.getCourseId());
        result.put("status", status);
        result.put("totalChapters", stats.total());
        result.put("doneChapters", stats.done());
        result.put("failedChapters", stats.failed());
        result.put("pendingChapters", stats.pending());
        result.put("missingChapters", stats.missing());
        result.put("message", plan.getMessage());
        List<Map<String, Object>> chapters = new ArrayList<>();
        for (GenerationTask task : tasks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("chapterId", task.getChapterId());
            item.put("title", task.getChapterTitle());
            item.put("status", task.getStatus());
            item.put("progress", task.getProgress());
            item.put("attempts", task.getAttempts());
            item.put("generatedCount", task.getGeneratedCount());
            item.put("message", task.getMessage());
            chapters.add(item);
        }
        result.put("chapters", chapters);
        return result;
    }

    private Map<Long, String> chapterTitles(Long userId, Long courseId) {
        Map<Long, String> result = tryChapterTitles(userId, courseId);
        return result == null ? Map.of() : result;
    }

    /** 返回 null 表示章节服务读取失败；空 Map 才是课程真的没有章节。 */
    private Map<Long, String> tryChapterTitles(Long userId, Long courseId) {
        Map<Long, String> result = new HashMap<>();
        try {
            Result<List<ChapterSummary>> response = chapterClient.list(userId, courseId);
            if (response == null || response.getData() == null) {
                return null;
            }
            for (ChapterSummary chapter : response.getData()) {
                result.put(chapter.id(), chapter.title());
            }
            return result;
        } catch (Exception e) {
            LOG.warn("读取章节标题失败: {}", e.getMessage());
            return null;
        }
    }

    private record ChapterStats(int total, int done, int failed, int pending, int missing, boolean resolved) {
    }

    /** 读取老师内容范围：失败时按没有老师范围回退，不静默改成全课程出题。 */
    private void markUnavailable(GenerationPlan plan, String message) {
        plan.setStatus("FAILED");
        plan.setTotalChapters(0);
        plan.setDoneChapters(0);
        plan.setFailedChapters(0);
        plan.setMessage(message);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    private TeacherScope teacherScope(Long userId, Long courseId) {
        try {
            Result<Map<String, Object>> response = knowledgeClient.teacherScope(userId, courseId);
            Map<String, Object> data = response == null ? null : response.getData();
            if (data == null) {
                return TeacherScope.none();
            }
            boolean hasTeacherScope = Boolean.TRUE.equals(data.get("hasTeacherScope"));
            Set<Long> knowledgeIds = longSet(data.get("knowledgeIds"));
            Set<Long> chapterIds = longSet(data.get("chapterIds"));
            List<Long> priorityKnowledgeIds = longList(data.get("priorityKnowledgeIds"));
            List<Long> priorityChapterIds = longList(data.get("priorityChapterIds"));
            if (priorityChapterIds.isEmpty()) {
                priorityChapterIds = new ArrayList<>(chapterIds);
            }
            return new TeacherScope(hasTeacherScope, knowledgeIds, chapterIds,
                    priorityKnowledgeIds, priorityChapterIds, false);
        } catch (Exception e) {
            LOG.warn("读取老师内容范围失败 userId={} courseId={}: {}", userId, courseId, e.getMessage());
            return TeacherScope.failed();
        }
    }

    private void scheduleRetry(Long planId) {
        CompletableFuture.delayedExecutor(15, java.util.concurrent.TimeUnit.SECONDS)
                .execute(() -> {
                    try {
                        submit(planId);
                    } catch (Exception e) {
                        LOG.warn("课程计划延迟重试提交失败 planId={}: {}", planId, e.getMessage());
                    }
                });
    }

    private Set<Long> longSet(Object value) {
        Set<Long> result = new java.util.HashSet<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Number number) {
                    result.add(number.longValue());
                }
            }
        }
        return result;
    }

    private List<Long> longList(Object value) {
        List<Long> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Number number) {
                    result.add(number.longValue());
                }
            }
        }
        return result;
    }

    private record TeacherScope(boolean hasTeacherScope, Set<Long> knowledgeIds, Set<Long> chapterIds,
                                List<Long> priorityKnowledgeIds, List<Long> priorityChapterIds,
                                boolean lookupFailed) {
        static TeacherScope none() {
            return new TeacherScope(false, Set.of(), Set.of(), List.of(), List.of(), false);
        }

        static TeacherScope failed() {
            return new TeacherScope(false, Set.of(), Set.of(), List.of(), List.of(), true);
        }

        boolean scoped() {
            return hasTeacherScope && !knowledgeIds.isEmpty() && !chapterIds.isEmpty();
        }
    }

    private List<KnowledgeSummary> data(Result<List<KnowledgeSummary>> response) {
        return response == null || response.getData() == null ? List.of() : response.getData();
    }

    private String fingerprint(List<KnowledgeSummary> knowledge, boolean teacherScope) {
        String raw = knowledge.stream()
                .map(k -> String.valueOf(k.id()))
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining(","));
        if (teacherScope) {
            raw = raw + "|TEACHER";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            String hex = sb.toString();
            // fingerprint 列是 varchar(64)，老师范围模式用 T 前缀截断，避免超出列宽。
            return teacherScope ? "T" + hex.substring(0, 63) : hex;
        } catch (Exception e) {
            String fallback = Integer.toHexString(raw.hashCode());
            return teacherScope ? ("T" + fallback) : fallback;
        }
    }

    private int safeAttempts(GenerationTask task) {
        return task.getAttempts() == null ? 0 : task.getAttempts();
    }

    private int zero(Integer value) {
        return value == null ? 0 : value;
    }

    private int intValue(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }
}

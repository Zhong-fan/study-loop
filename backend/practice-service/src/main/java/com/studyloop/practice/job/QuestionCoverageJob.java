package com.studyloop.practice.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.contract.KnowledgeSummary;
import com.studyloop.contract.KnowledgeTopicSummary;
import com.studyloop.contract.KnowledgeChainSummary;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.service.QuestionGenerateTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** 覆盖率巡检：每章低于目标题量时，把缺口交给持久化出题队列。 */
// [注解] @Component：通用 Spring 组件：注册为 Bean 后与 @Scheduled 配合成为后台任务；它属于任务线程，不接收 HTTP 请求，也不直接暴露给 Gateway。
@Component
public class QuestionCoverageJob {
    private static final Logger LOG = LoggerFactory.getLogger(QuestionCoverageJob.class);
    private final QuestionMapper questionMapper;
    private final ContentKnowledgeClient knowledgeClient;
    private final QuestionGenerateTaskService taskService;

    // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
    @Value("${app.coverage.max-queued-per-run:20}")
    private int maxQueued;

    public QuestionCoverageJob(QuestionMapper questionMapper, ContentKnowledgeClient knowledgeClient,
                               QuestionGenerateTaskService taskService) {
        this.questionMapper = questionMapper;
        this.knowledgeClient = knowledgeClient;
        this.taskService = taskService;
    }

    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(initialDelayString = "${app.coverage.initial-delay-ms:300000}",
            fixedDelayString = "${app.coverage.interval-ms:21600000}")
    public void run() {
        List<Map<String, Object>> pairs = questionMapper.selectMaps(new QueryWrapper<Question>()
                .select("DISTINCT user_id AS userId", "course_id AS courseId")
                .eq("deleted", 0));
        int queued = 0;
        for (Map<String, Object> pair : pairs) {
            if (queued >= maxQueued) break;
            Long userId = longValue(pair.get("userId"));
            Long courseId = longValue(pair.get("courseId"));
            if (userId == null || courseId == null) continue;
            // 现在自动出题只由老师内容计划驱动；考点巡检只允许补充老师范围内章节。
            Set<Long> teacherChapterIds = new HashSet<>();
            boolean hasTeacherScope = false;
            try {
                var scopeResponse = knowledgeClient.teacherScope(userId, courseId);
                Map<String, Object> scope = scopeResponse == null ? null : scopeResponse.getData();
                hasTeacherScope = scope != null && Boolean.TRUE.equals(scope.get("hasTeacherScope"));
                if (scope != null && scope.get("chapterIds") instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Number number) {
                            teacherChapterIds.add(number.longValue());
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("覆盖率巡检读取老师内容范围失败 userId={} courseId={}: {}", userId, courseId, e.getMessage());
            }
            if (!hasTeacherScope || teacherChapterIds.isEmpty()) {
                continue;
            }
            Map<Long, Long> counts = new HashMap<>();
            for (Map<String, Object> row : questionMapper.selectMaps(new QueryWrapper<Question>()
                    .select("chapter_id AS chapterId", "COUNT(*) AS cnt")
                    .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0)
                    .isNotNull("chapter_id").groupBy("chapter_id"))) {
                Long chapterId = longValue(row.get("chapterId"));
                Long cnt = longValue(row.get("cnt"));
                if (chapterId != null) counts.put(chapterId, cnt == null ? 0 : cnt);
            }
            List<KnowledgeSummary> knowledge = knowledgeClient.byCourse(userId, courseId).getData();
            if (knowledge == null) continue;
            // 主题覆盖和知识串覆盖都要参与巡检；主题齐了不代表链题齐了。
            Map<Long, List<Long>> chainByChapter = new HashMap<>();
            try {
                List<KnowledgeChainSummary> allChains = knowledgeClient.allChains(userId, courseId).getData();
                if (allChains != null) {
                    for (KnowledgeChainSummary c : allChains) {
                        if ("CHAIN".equals(c.kind()) && c.chapterId() != null) {
                            chainByChapter.computeIfAbsent(c.chapterId(), k -> new java.util.ArrayList<>()).add(c.id());
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("覆盖率巡检读取知识串失败 userId={} courseId={}: {}", userId, courseId, e.getMessage());
            }
            Map<Long, Set<Long>> coveredChains = new HashMap<>();
            for (Question q : questionMapper.selectList(new QueryWrapper<Question>()
                    .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0)
                    .eq("review_status", "ACCEPTED").isNotNull("chain_id").isNotNull("chapter_id"))) {
                coveredChains.computeIfAbsent(q.getChapterId(), k -> new HashSet<>()).add(q.getChainId());
            }
            Map<Long, Integer> knowledgeByChapter = new HashMap<>();
            for (KnowledgeSummary k : knowledge) {
                if (k.chapterId() != null) knowledgeByChapter.merge(k.chapterId(), 1, Integer::sum);
            }
            for (Long chapterId : knowledgeByChapter.keySet()) {
                if (queued >= maxQueued) break;
                if (!teacherChapterIds.contains(chapterId)) {
                    continue;
                }
                long current = counts.getOrDefault(chapterId, 0L);
                int chapterTarget;
                try {
                    List<KnowledgeTopicSummary> topics = knowledgeClient.topics(userId, courseId, chapterId).getData();
                    if (topics == null || topics.isEmpty()) {
                        // 还没归并主题的章节交给归并任务，不硬编码题量
                        continue;
                    }
                    chapterTarget = topics.size();
                } catch (Exception ignored) {
                    continue;
                }
                List<Long> chainIds = chainByChapter.getOrDefault(chapterId, java.util.List.of());
                boolean chainMissing = chainIds.stream()
                        .anyMatch(id -> !coveredChains.getOrDefault(chapterId, Set.of()).contains(id));
                if (current < chapterTarget || chainMissing) {
                    taskService.start(userId, courseId, chapterId, chapterTarget);
                    queued++;
                    LOG.info("覆盖率补题 user={} course={} chapter={} current={} target={} chainMissing={}",
                            userId, courseId, chapterId, current, chapterTarget, chainMissing);
                }
            }
        }
        LOG.info("覆盖率巡检结束，本轮排队 {} 个章节", queued);
    }

    private Long longValue(Object v) {
        return v == null ? null : Long.valueOf(String.valueOf(v));
    }
}

package com.studyloop.content.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeTopic;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.KnowledgeTopicMapper;
import com.studyloop.content.service.KnowledgeConsolidationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 章节知识点超过 20 且尚未归并时，后台自动归并。 */
// [注解] @Component：通用 Spring 组件：注册为 Bean 后与 @Scheduled 配合成为后台任务；它属于任务线程，不接收 HTTP 请求，也不直接暴露给 Gateway。
@Component
public class KnowledgeConsolidationJob {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeConsolidationJob.class);
    private final KnowledgeMapper knowledgeMapper;
    private final KnowledgeTopicMapper topicMapper;
    private final KnowledgeConsolidationService consolidationService;

    public KnowledgeConsolidationJob(KnowledgeMapper knowledgeMapper, KnowledgeTopicMapper topicMapper,
                                     KnowledgeConsolidationService consolidationService) {
        this.knowledgeMapper = knowledgeMapper;
        this.topicMapper = topicMapper;
        this.consolidationService = consolidationService;
    }

    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(initialDelayString = "${app.consolidation.initial-delay-ms:120000}",
            fixedDelayString = "${app.consolidation.interval-ms:3600000}")
    public void run() {
        List<Map<String, Object>> chapters = knowledgeMapper.selectMaps(new QueryWrapper<Knowledge>()
                .select("user_id AS userId", "course_id AS courseId", "chapter_id AS chapterId", "COUNT(*) AS cnt")
                .eq("deleted", 0).isNotNull("chapter_id")
                .groupBy("user_id", "course_id", "chapter_id")
                .having("COUNT(*) > 0"));
        int done = 0;
        for (Map<String, Object> row : chapters) {
            if (done >= 2) break;
            Long userId = longValue(row.get("userId"));
            Long courseId = longValue(row.get("courseId"));
            Long chapterId = longValue(row.get("chapterId"));
            if (userId == null || courseId == null || chapterId == null) continue;
            long topics = topicMapper.selectCount(new QueryWrapper<KnowledgeTopic>()
                    .eq("chapter_id", chapterId).eq("deleted", 0));
            if (topics > 0) continue;
            try {
                consolidationService.consolidate(userId, courseId, chapterId);
                done++;
            } catch (Exception e) {
                LOG.warn("自动归并章节失败 chapterId={}", chapterId, e);
            }
        }
    }

    private Long longValue(Object value) {
        return value == null ? null : Long.valueOf(String.valueOf(value));
    }
}

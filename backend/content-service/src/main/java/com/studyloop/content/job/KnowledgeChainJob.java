package com.studyloop.content.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeChain;
import com.studyloop.content.entity.KnowledgeTopic;
import com.studyloop.content.mapper.KnowledgeChainMapper;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.KnowledgeTopicMapper;
import com.studyloop.content.service.KnowledgeChainService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 已有主题但还没有知识串的章节，后台自动补知识串；每轮最多 2 章。 */
// [注解] @Component：通用 Spring 组件：注册为 Bean 后与 @Scheduled 配合成为后台任务；它属于任务线程，不接收 HTTP 请求，也不直接暴露给 Gateway。
@Component
public class KnowledgeChainJob {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeChainJob.class);
    private final KnowledgeMapper knowledgeMapper;
    private final KnowledgeTopicMapper topicMapper;
    private final KnowledgeChainMapper chainMapper;
    private final KnowledgeChainService chainService;

    public KnowledgeChainJob(KnowledgeMapper knowledgeMapper, KnowledgeTopicMapper topicMapper,
                             KnowledgeChainMapper chainMapper, KnowledgeChainService chainService) {
        this.knowledgeMapper = knowledgeMapper;
        this.topicMapper = topicMapper;
        this.chainMapper = chainMapper;
        this.chainService = chainService;
    }

    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(initialDelayString = "${app.chain-consolidation.initial-delay-ms:180000}",
            fixedDelayString = "${app.chain-consolidation.interval-ms:3600000}")
    public void run() {
        List<Map<String, Object>> chapters = knowledgeMapper.selectMaps(new QueryWrapper<Knowledge>()
                .select("user_id AS userId", "course_id AS courseId", "chapter_id AS chapterId", "COUNT(*) AS cnt")
                .eq("deleted", 0).isNotNull("chapter_id")
                .groupBy("user_id", "course_id", "chapter_id")
                .having("COUNT(*) > 0"));
        int attempted = 0;
        for (Map<String, Object> row : chapters) {
            if (attempted >= 2) break;
            Long userId = longValue(row.get("userId"));
            Long courseId = longValue(row.get("courseId"));
            Long chapterId = longValue(row.get("chapterId"));
            if (userId == null || courseId == null || chapterId == null) continue;
            long topics = topicMapper.selectCount(new QueryWrapper<KnowledgeTopic>()
                    .eq("chapter_id", chapterId).eq("deleted", 0));
            if (topics == 0) continue;
            long chains = chainMapper.selectCount(new QueryWrapper<KnowledgeChain>()
                    .eq("chapter_id", chapterId).eq("deleted", 0));
            long aiFailed = chainMapper.selectCount(new QueryWrapper<KnowledgeChain>()
                    .eq("chapter_id", chapterId).eq("deleted", 0).eq("ai_failed", 1));
            // 正常已有单元跳过；AI 失败兜底的全点章节需要继续重试
            if (chains > 0 && aiFailed == 0) continue;
            try {
                var result = chainService.consolidate(userId, courseId, chapterId);
                attempted++;
                LOG.info("自动归并知识串 chapterId={} result={}", chapterId, result);
            } catch (Exception e) {
                attempted++;
                LOG.warn("自动归并知识串失败 chapterId={}", chapterId, e);
            }
        }
    }

    private Long longValue(Object value) {
        return value == null ? null : Long.valueOf(String.valueOf(value));
    }
}

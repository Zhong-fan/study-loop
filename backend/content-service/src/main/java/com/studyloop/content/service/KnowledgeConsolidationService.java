package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.client.AiKnowledgeClient;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeTopic;
import com.studyloop.content.entity.KnowledgeTopicMember;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.KnowledgeTopicMapper;
import com.studyloop.content.mapper.KnowledgeTopicMemberMapper;
import com.studyloop.contract.KnowledgeTopicSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 章节知识点归并：原始点保留，归并成 10-20 个主题。
 * AI 输出不合格时用确定性分组兜底，保证每个原始点都有归属。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeConsolidationService {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeConsolidationService.class);
    private final KnowledgeMapper knowledgeMapper;
    private final ChapterMapper chapterMapper;
    private final KnowledgeTopicMapper topicMapper;
    private final KnowledgeTopicMemberMapper memberMapper;
    private final AiKnowledgeClient aiClient;
    private final TransactionTemplate transactionTemplate;

    public KnowledgeConsolidationService(KnowledgeMapper knowledgeMapper, ChapterMapper chapterMapper,
                                         KnowledgeTopicMapper topicMapper, KnowledgeTopicMemberMapper memberMapper,
                                         AiKnowledgeClient aiClient, PlatformTransactionManager transactionManager) {
        this.knowledgeMapper = knowledgeMapper;
        this.chapterMapper = chapterMapper;
        this.topicMapper = topicMapper;
        this.memberMapper = memberMapper;
        this.aiClient = aiClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public Map<String, Object> consolidate(Long userId, Long courseId, Long chapterId) {
        Chapter chapter = chapterMapper.selectById(chapterId);
        if (chapter == null || chapter.getDeleted() == 1 || !userId.equals(chapter.getUserId())
                || !courseId.equals(chapter.getCourseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "章节不存在");
        }
        List<Knowledge> raw = knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                .eq("chapter_id", chapterId).eq("user_id", userId).eq("deleted", 0)
                .orderByAsc("page_no").orderByAsc("id"));
        List<Knowledge> teaching = raw.stream().filter(k -> !isMeta(k.getName())).toList();
        if (teaching.isEmpty()) {
            return Map.of("raw", raw.size(), "teaching", 0, "topics", 0, "skipped", true);
        }

        List<Map<String, Object>> payload = new ArrayList<>();
        for (Knowledge k : teaching) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", k.getId());
            item.put("name", k.getName());
            item.put("type", k.getType());
            item.put("importance", k.getImportance());
            item.put("page", k.getPageNo());
            payload.add(item);
        }
        List<JsonNode> candidates = new ArrayList<>();
        int chunkSize = 12;
        try {
            for (int from = 0; from < payload.size(); from += chunkSize) {
                List<Map<String, Object>> chunk = payload.subList(from, Math.min(from + chunkSize, payload.size()));
                Map<String, Object> body = Map.of("chapter", chapter.getTitle(), "knowledge", chunk);
                List<JsonNode> part = aiClient.consolidate(userId, body).getData();
                if (part == null || part.isEmpty()) {
                    candidates = List.of();
                    break;
                }
                candidates.addAll(part);
            }
        } catch (Exception e) {
            LOG.warn("知识点归并 AI 失败，使用确定性兜底 chapterId={}", chapterId, e);
            candidates = List.of();
        }

        List<TopicDraft> topics = parse(candidates, teaching);
        if (topics == null) {
            topics = fallback(teaching);
        }
        boolean reviewed = false;
        try {
            List<TopicDraft> reviewedAll = new ArrayList<>();
            int reviewChunk = 5;
            boolean any = false;
            for (int from = 0; from < topics.size(); from += reviewChunk) {
                List<TopicDraft> chunk = topics.subList(from, Math.min(from + reviewChunk, topics.size()));
                List<Map<String, Object>> topicPayload = new ArrayList<>();
                java.util.Set<Long> chunkIds = new java.util.HashSet<>();
                for (TopicDraft topic : chunk) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", topic.name());
                    item.put("summary", topic.summary());
                    item.put("memberIds", topic.memberIds());
                    topicPayload.add(item);
                    chunkIds.addAll(topic.memberIds());
                }
                List<Knowledge> chunkKnowledge = teaching.stream()
                        .filter(k -> chunkIds.contains(k.getId())).toList();
                Map<String, Object> reviewBody = Map.of("chapter", chapter.getTitle(), "topics", topicPayload);
                List<JsonNode> reviewedNodes = aiClient.reviewTopics(userId, reviewBody).getData();
                List<TopicDraft> reviewedChunk = parse(reviewedNodes, chunkKnowledge);
                if (reviewedChunk == null || reviewedChunk.isEmpty()) {
                    reviewedAll.addAll(chunk);
                } else {
                    reviewedAll.addAll(reviewedChunk);
                    any = true;
                }
            }
            if (any && !reviewedAll.isEmpty()) {
                topics = reviewedAll;
                reviewed = true;
            }
        } catch (Exception e) {
            LOG.warn("AI 主题复核失败，保留第一版 chapterId={}", chapterId, e);
        }
        boolean globalMerged = false;
        try {
            List<Map<String, Object>> indexed = new ArrayList<>();
            for (int i = 0; i < topics.size(); i++) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("index", i);
                item.put("name", topics.get(i).name());
                item.put("summary", topics.get(i).summary());
                indexed.add(item);
            }
            List<JsonNode> groups = aiClient.reviewGlobal(userId,
                    Map.of("chapter", chapter.getTitle(), "topics", indexed)).getData();
            List<TopicDraft> merged = applyGlobal(topics, groups);
            if (merged != null && !merged.isEmpty()) {
                topics = merged;
                globalMerged = true;
            }
        } catch (Exception e) {
            LOG.warn("AI 全局主题复核失败，保留分块结果 chapterId={}", chapterId, e);
        }
        if (!reviewed && !globalMerged) {
            topics = compact(topics, topics.size());
        }
        List<TopicDraft> finalTopics = topics;
        transactionTemplate.executeWithoutResult(status -> save(userId, courseId, chapterId, finalTopics));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("raw", raw.size());
        result.put("teaching", teaching.size());
        result.put("topics", topics.size());
        result.put("reviewed", reviewed);
        result.put("globalMerged", globalMerged);
        result.put("skipped", false);
        return result;
    }

    public List<KnowledgeTopicSummary> list(Long userId, Long courseId, Long chapterId) {
        List<KnowledgeTopic> topics = topicMapper.selectList(new QueryWrapper<KnowledgeTopic>()
                .eq("chapter_id", chapterId).eq("course_id", courseId).eq("user_id", userId)
                .eq("deleted", 0).orderByAsc("id"));
        if (topics.isEmpty()) return List.of();
        List<Long> ids = topics.stream().map(KnowledgeTopic::getId).toList();
        Map<Long, List<Long>> members = new LinkedHashMap<>();
        for (KnowledgeTopicMember m : memberMapper.selectList(new QueryWrapper<KnowledgeTopicMember>()
                .in("topic_id", ids))) {
            members.computeIfAbsent(m.getTopicId(), k -> new ArrayList<>()).add(m.getKnowledgeId());
        }
        return topics.stream().map(t -> new KnowledgeTopicSummary(t.getId(), t.getChapterId(), t.getName(),
                t.getSummary(), t.getImportance(), members.getOrDefault(t.getId(), List.of()))).toList();
    }

    /** 课程介绍/教材/先修后续不属于可出题教学内容，归并时剔除。 */
    private boolean isMeta(String name) {
        if (name == null) return true;
        String n = name.replace(" ", "");
        if (n.contains("安装必要性") || n.contains("参考教材") || n.contains("主流参考")
                || n.contains("先修课程") || n.contains("后续课程") || n.contains("课程性质")
                || n.contains("课程介绍") || n.contains("学习路线") || n.contains("实例化学习")) {
            return true;
        }
        return n.contains("教材") && !n.contains("教材内容");
    }

    private List<TopicDraft> parse(List<JsonNode> candidates, List<Knowledge> raw) {
        if (candidates == null || candidates.isEmpty()) return null;
        Set<Long> expected = new HashSet<>();
        for (Knowledge k : raw) expected.add(k.getId());
        Set<Long> seen = new HashSet<>();
        List<TopicDraft> result = new ArrayList<>();
        for (JsonNode node : candidates) {
            String name = node.path("name").asText("").trim();
            if (name.isEmpty()) continue;
            List<Long> memberIds = new ArrayList<>();
            for (JsonNode id : node.path("memberIds")) {
                if (!id.canConvertToLong()) continue;
                long value = id.asLong();
                if (expected.contains(value) && seen.add(value)) {
                    memberIds.add(value);
                }
            }
            if (!memberIds.isEmpty()) {
                result.add(new TopicDraft(name, node.path("summary").asText("").trim(), memberIds));
            }
        }
        if (result.isEmpty()) return null;

        // AI 可能把部分细点当成同义点省略；漏掉的点补进已有主题，保证教学点全覆盖
        List<Long> missing = new ArrayList<>();
        for (Knowledge k : raw) {
            if (!seen.contains(k.getId())) missing.add(k.getId());
        }
        int i = 0;
        for (Long id : missing) {
            TopicDraft topic = result.get(i % result.size());
            topic.memberIds().add(id);
            i++;
        }
        return result;
    }

    /** 应用全局合并组：组内合并，未命中的主题保持原样。 */
    private List<TopicDraft> applyGlobal(List<TopicDraft> topics, List<JsonNode> groups) {
        if (groups == null || groups.isEmpty()) return null;
        boolean[] used = new boolean[topics.size()];
        List<TopicDraft> result = new ArrayList<>();
        for (JsonNode group : groups) {
            List<Integer> indexes = new ArrayList<>();
            for (JsonNode idx : group.path("merge")) {
                int i = idx.asInt(-1);
                if (i >= 0 && i < topics.size() && !used[i]) indexes.add(i);
            }
            if (indexes.size() < 2) continue;
            String name = group.path("name").asText("").trim();
            if (name.isEmpty()) name = topics.get(indexes.get(0)).name();
            List<Long> members = new ArrayList<>();
            StringBuilder summary = new StringBuilder();
            for (int i : indexes) {
                used[i] = true;
                for (Long id : topics.get(i).memberIds()) if (!members.contains(id)) members.add(id);
                if (summary.isEmpty()) summary.append(topics.get(i).summary());
            }
            result.add(new TopicDraft(name, summary.toString(), members));
        }
        for (int i = 0; i < topics.size(); i++) if (!used[i]) result.add(topics.get(i));
        return result;
    }

    /** 合并近义主题，并把数量压到目标值；只合并不丢成员。 */
    private List<TopicDraft> compact(List<TopicDraft> input, int target) {
        List<TopicDraft> result = new ArrayList<>(input);
        boolean merged = true;
        while (merged) {
            merged = false;
            outer:
            for (int i = 0; i < result.size(); i++) {
                for (int j = i + 1; j < result.size(); j++) {
                    if (similar(result.get(i).name(), result.get(j).name())) {
                        result.set(i, merge(result.get(i), result.get(j)));
                        result.remove(j);
                        merged = true;
                        break outer;
                    }
                }
            }
        }
        while (result.size() > target) {
            int bestI = 0, bestJ = 1;
            double best = -1;
            for (int i = 0; i < result.size(); i++) {
                for (int j = i + 1; j < result.size(); j++) {
                    double score = similarity(result.get(i).name(), result.get(j).name());
                    if (score > best) {
                        best = score;
                        bestI = i;
                        bestJ = j;
                    }
                }
            }
            result.set(bestI, merge(result.get(bestI), result.get(bestJ)));
            result.remove(bestJ);
        }
        return result;
    }

    private TopicDraft merge(TopicDraft a, TopicDraft b) {
        List<Long> members = new ArrayList<>(a.memberIds());
        for (Long id : b.memberIds()) if (!members.contains(id)) members.add(id);
        String name = a.name().length() <= b.name().length() ? a.name() : b.name();
        String summary = (a.summary() == null ? "" : a.summary());
        if (b.summary() != null && !b.summary().isBlank()) {
            summary = summary.isBlank() ? b.summary() : summary + "；" + b.summary();
        }
        return new TopicDraft(name, summary, members);
    }

    private boolean similar(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        if (na.equals(nb)) return true;
        if (na.length() >= 4 && nb.length() >= 4 && (na.contains(nb) || nb.contains(na))) return true;
        return similarity(a, b) >= 0.62;
    }

    private double similarity(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        if (na.isEmpty() || nb.isEmpty()) return 0;
        java.util.Set<String> ga = new java.util.HashSet<>();
        java.util.Set<String> gb = new java.util.HashSet<>();
        for (int i = 0; i < na.length() - 1; i++) ga.add(na.substring(i, i + 2));
        for (int i = 0; i < nb.length() - 1; i++) gb.add(nb.substring(i, i + 2));
        if (ga.isEmpty() || gb.isEmpty()) return 0;
        java.util.Set<String> inter = new java.util.HashSet<>(ga);
        inter.retainAll(gb);
        return (double) inter.size() / (ga.size() + gb.size() - inter.size());
    }

    private String normalize(String s) {
        return s == null ? "" : s.replaceAll("[\\s\\p{P}]", "").replace("与", "").replace("和", "").toLowerCase();
    }

    /** AI 不可用时的兜底：按页码顺序切成 15 组，组名取前两个知识点。 */
    private List<TopicDraft> fallback(List<Knowledge> raw) {
        int target = Math.max(2, Math.min(raw.size(), (int) Math.ceil(raw.size() / 8.0)));
        List<Knowledge> sorted = new ArrayList<>(raw);
        sorted.sort(Comparator.comparingInt((Knowledge k) -> k.getPageNo() == null ? 0 : k.getPageNo())
                .thenComparingLong(Knowledge::getId));
        List<TopicDraft> result = new ArrayList<>();
        int from = 0;
        for (int i = 0; i < target; i++) {
            int to = (int) Math.round((i + 1) * (double) sorted.size() / target);
            if (to <= from) continue;
            List<Knowledge> group = sorted.subList(from, Math.min(to, sorted.size()));
            StringBuilder name = new StringBuilder(group.get(0).getName());
            if (group.size() > 1) name.append(" / ").append(group.get(1).getName());
            StringBuilder summary = new StringBuilder();
            for (Knowledge k : group.stream().limit(6).toList()) {
                if (!summary.isEmpty()) summary.append("；");
                summary.append(k.getName());
            }
            result.add(new TopicDraft(name.toString(), summary.toString(),
                    group.stream().map(Knowledge::getId).toList()));
            from = to;
        }
        return result;
    }

    private void save(Long userId, Long courseId, Long chapterId, List<TopicDraft> topics) {
        List<KnowledgeTopic> old = topicMapper.selectList(new QueryWrapper<KnowledgeTopic>()
                .eq("chapter_id", chapterId).eq("deleted", 0));
        if (!old.isEmpty()) {
            List<Long> oldIds = old.stream().map(KnowledgeTopic::getId).toList();
            topicMapper.update(null, new UpdateWrapper<KnowledgeTopic>()
                    .in("id", oldIds).set("deleted", 1));
            memberMapper.delete(new QueryWrapper<KnowledgeTopicMember>().in("topic_id", oldIds));
        }
        for (TopicDraft draft : topics) {
            KnowledgeTopic topic = new KnowledgeTopic();
            topic.setUserId(userId);
            topic.setCourseId(courseId);
            topic.setChapterId(chapterId);
            topic.setName(draft.name.length() > 100 ? draft.name.substring(0, 100) : draft.name);
            topic.setSummary(draft.summary.length() > 500 ? draft.summary.substring(0, 500) : draft.summary);
            topic.setImportance(3);
            topic.setCreatedAt(LocalDateTime.now());
            topic.setDeleted(0L);
            topicMapper.insert(topic);
            for (Long memberId : draft.memberIds) {
                KnowledgeTopicMember member = new KnowledgeTopicMember();
                member.setTopicId(topic.getId());
                member.setKnowledgeId(memberId);
                memberMapper.insert(member);
            }
        }
    }

    private record TopicDraft(String name, String summary, List<Long> memberIds) {
    }
}

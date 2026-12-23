package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.client.AiKnowledgeClient;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeChain;
import com.studyloop.content.entity.KnowledgeChainStep;
import com.studyloop.content.entity.KnowledgeTopic;
import com.studyloop.content.entity.KnowledgeTopicMember;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.mapper.KnowledgeChainMapper;
import com.studyloop.content.mapper.KnowledgeChainStepMapper;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.KnowledgeTopicMapper;
import com.studyloop.content.mapper.KnowledgeTopicMemberMapper;
import com.studyloop.contract.KnowledgeChainStepSummary;
import com.studyloop.contract.KnowledgeChainSummary;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 知识串归并：把章节主题整理成有顺序的 CHAIN（出综合题）与 POINT（出单选/填空）。
 * 主题只是候选；AI 可按实际内容合并/拆分，但每个主题必须落到某个单元一次。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeChainService {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeChainService.class);
    private final ChapterMapper chapterMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final KnowledgeTopicMapper topicMapper;
    private final KnowledgeTopicMemberMapper topicMemberMapper;
    private final KnowledgeChainMapper chainMapper;
    private final KnowledgeChainStepMapper stepMapper;
    private final AiKnowledgeClient aiClient;
    private final TransactionTemplate transactionTemplate;

    public KnowledgeChainService(ChapterMapper chapterMapper, KnowledgeMapper knowledgeMapper,
                                 KnowledgeTopicMapper topicMapper, KnowledgeTopicMemberMapper topicMemberMapper,
                                 KnowledgeChainMapper chainMapper, KnowledgeChainStepMapper stepMapper,
                                 AiKnowledgeClient aiClient, PlatformTransactionManager transactionManager) {
        this.chapterMapper = chapterMapper;
        this.knowledgeMapper = knowledgeMapper;
        this.topicMapper = topicMapper;
        this.topicMemberMapper = topicMemberMapper;
        this.chainMapper = chainMapper;
        this.stepMapper = stepMapper;
        this.aiClient = aiClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public Map<String, Object> consolidate(Long userId, Long courseId, Long chapterId) {
        Chapter chapter = chapterMapper.selectById(chapterId);
        if (chapter == null || chapter.getDeleted() == 1 || !userId.equals(chapter.getUserId())
                || !courseId.equals(chapter.getCourseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "章节不存在");
        }
        List<KnowledgeTopic> topics = topicMapper.selectList(new QueryWrapper<KnowledgeTopic>()
                .eq("chapter_id", chapterId).eq("course_id", courseId).eq("user_id", userId)
                .eq("deleted", 0).orderByAsc("id"));
        if (topics.isEmpty()) {
            return Map.of("chapterId", chapterId, "topics", 0, "units", 0, "chains", 0, "points", 0,
                    "skipped", true);
        }
        Set<Long> topicIds = topics.stream().map(KnowledgeTopic::getId).collect(Collectors.toSet());
        List<KnowledgeTopicMember> memberships = topicMemberMapper.selectList(new QueryWrapper<KnowledgeTopicMember>()
                .in("topic_id", topicIds));
        Map<Long, List<Long>> membersByTopic = new LinkedHashMap<>();
        for (KnowledgeTopicMember m : memberships) {
            membersByTopic.computeIfAbsent(m.getTopicId(), k -> new ArrayList<>()).add(m.getKnowledgeId());
        }
        Set<Long> allKnowledgeIds = memberships.stream().map(KnowledgeTopicMember::getKnowledgeId)
                .collect(Collectors.toSet());
        Map<Long, Knowledge> knowledgeById = new LinkedHashMap<>();
        if (!allKnowledgeIds.isEmpty()) {
            for (Knowledge k : knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                    .in("id", allKnowledgeIds).eq("user_id", userId).eq("deleted", 0))) {
                knowledgeById.put(k.getId(), k);
            }
        }
        List<Map<String, Object>> payloadTopics = new ArrayList<>();
        for (KnowledgeTopic topic : topics) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", topic.getId());
            item.put("name", topic.getName());
            item.put("summary", topic.getSummary() == null ? "" : topic.getSummary());
            List<Map<String, Object>> members = new ArrayList<>();
            for (Long kid : membersByTopic.getOrDefault(topic.getId(), List.of())) {
                Knowledge k = knowledgeById.get(kid);
                if (k == null) continue;
                Map<String, Object> km = new LinkedHashMap<>();
                km.put("id", k.getId());
                km.put("name", k.getName());
                km.put("type", k.getType());
                km.put("importance", k.getImportance());
                km.put("page", k.getPageNo());
                members.add(km);
            }
            item.put("members", members);
            payloadTopics.add(item);
        }

        List<JsonNode> candidates = new ArrayList<>();
        boolean aiEmpty = true;
        String aiError = null;
        final int batchSize = 10;
        for (int start = 0; start < payloadTopics.size(); start += batchSize) {
            List<Map<String, Object>> batch = payloadTopics.subList(start,
                    Math.min(start + batchSize, payloadTopics.size()));
            try {
                List<JsonNode> data = aiClient.consolidateChains(userId,
                        Map.of("chapter", chapter.getTitle(), "topics", batch)).getData();
                if (data == null || data.isEmpty()) {
                    aiEmpty = candidates.isEmpty();
                    if (aiError == null) aiError = "AI 未返回有效知识串，批次已兜底";
                    LOG.warn("知识串 AI 批次为空 chapterId={} batchStart={} topics={}",
                            chapterId, start, batch.size());
                } else {
                    candidates.addAll(data);
                    aiEmpty = false;
                }
            } catch (Exception e) {
                aiError = e.getMessage() == null ? "AI 调用失败" : e.getMessage();
                LOG.warn("知识串 AI 归并失败 chapterId={} batchStart={}: {}",
                        chapterId, start, aiError);
            }
        }

        if (aiEmpty) {
            List<KnowledgeChain> existing = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                    .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId)
                    .eq("deleted", 0));
            if (!existing.isEmpty()) {
                Map<String, Object> kept = new LinkedHashMap<>();
                kept.put("chapterId", chapterId);
                kept.put("topics", topics.size());
                kept.put("units", existing.size());
                kept.put("chains", existing.stream().filter(c -> "CHAIN".equals(c.getKind())).count());
                kept.put("points", existing.stream().filter(c -> "POINT".equals(c.getKind())).count());
                kept.put("aiFailed", aiError != null ? aiError : "AI 未返回有效知识串，已保留原有知识串");
                kept.put("preserved", true);
                boolean hasChain = existing.stream().anyMatch(c -> "CHAIN".equals(c.getKind()));
                if (!hasChain) {
                    chainMapper.update(null, new UpdateWrapper<KnowledgeChain>()
                            .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId)
                            .set("ai_failed", 1));
                }
                kept.put("skipped", false);
                return kept;
            }
        }

        List<ChainDraft> units = parse(candidates, topics, membersByTopic, knowledgeById);
        Set<Long> used = units.stream().flatMap(u -> u.topicIds.stream()).collect(Collectors.toSet());
        // 兜底：AI 漏掉的主题必须保留成 POINT，保证所有主题都能出客观题。
        for (KnowledgeTopic topic : topics) {
            if (used.contains(topic.getId())) continue;
            List<Long> memberIds = membersByTopic.getOrDefault(topic.getId(), List.of());
            List<StepDraft> steps = List.of(new StepDraft(1, "掌握",
                    topic.getSummary() == null ? topic.getName() : topic.getSummary(),
                    List.of(topic.getId()), memberIds));
            units.add(new ChainDraft("POINT", topic.getName(),
                    "围绕「" + topic.getName() + "」的客观题",
                    topic.getSummary() == null ? "" : topic.getSummary(), steps,
                    List.of(topic.getId()), memberIds));
        }
        List<ChainDraft> finalUnits = units;
        transactionTemplate.executeWithoutResult(status -> save(userId, courseId, chapterId, finalUnits));
        boolean failed = aiError != null || aiEmpty;
        chainMapper.update(null, new UpdateWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId)
                .set("ai_failed", failed ? 1 : 0));
        int chains = (int) units.stream().filter(u -> "CHAIN".equals(u.kind)).count();
        int points = (int) units.stream().filter(u -> "POINT".equals(u.kind)).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chapterId", chapterId);
        result.put("topics", topics.size());
        result.put("units", units.size());
        result.put("chains", chains);
        result.put("points", points);
        result.put("aiFailed", aiError != null ? aiError
                : (aiEmpty ? "AI 未返回有效知识串，已兜底为单点" : null));
        result.put("skipped", false);
        return result;
    }

    public List<Map<String, Object>> list(Long userId, Long courseId, Long chapterId) {
        List<KnowledgeChain> chains = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId)
                .eq("deleted", 0).orderByAsc("kind").orderByAsc("id"));
        if (chains.isEmpty()) return List.of();
        List<Long> ids = chains.stream().map(KnowledgeChain::getId).toList();
        Map<Long, List<KnowledgeChainStep>> steps = new LinkedHashMap<>();
        for (KnowledgeChainStep step : stepMapper.selectList(new QueryWrapper<KnowledgeChainStep>()
                .in("chain_id", ids).orderByAsc("step_no"))) {
            steps.computeIfAbsent(step.getChainId(), k -> new ArrayList<>()).add(step);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (KnowledgeChain c : chains) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", c.getId());
            item.put("name", c.getName());
            item.put("kind", c.getKind());
            item.put("coreQuestion", c.getCoreQuestion());
            item.put("summary", c.getSummary());
            item.put("stepCount", c.getStepCount());
            item.put("topicIds", csvIds(c.getTopicIds()));
            item.put("knowledgeIds", csvIds(c.getKnowledgeIds()));
            List<Map<String, Object>> stepList = new ArrayList<>();
            for (KnowledgeChainStep s : steps.getOrDefault(c.getId(), List.of())) {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("step", s.getStepNo());
                sm.put("action", s.getAction());
                sm.put("description", s.getDescription());
                sm.put("topicIds", csvIds(s.getTopicIds()));
                sm.put("knowledgeIds", csvIds(s.getKnowledgeIds()));
                stepList.add(sm);
            }
            item.put("steps", stepList);
            out.add(item);
        }
        return out;
    }

    public List<KnowledgeChainSummary> listAllSummaries(Long userId, Long courseId) {
        List<KnowledgeChain> all = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0)
                .orderByAsc("chapter_id").orderByAsc("kind").orderByAsc("id"));
        List<KnowledgeChainSummary> out = new ArrayList<>();
        Map<Long, List<KnowledgeChain>> byChapter = new LinkedHashMap<>();
        for (KnowledgeChain c : all) byChapter.computeIfAbsent(c.getChapterId(), k -> new ArrayList<>()).add(c);
        for (Map.Entry<Long, List<KnowledgeChain>> entry : byChapter.entrySet()) {
            List<Long> ids = entry.getValue().stream().map(KnowledgeChain::getId).toList();
            Map<Long, List<KnowledgeChainStep>> steps = new LinkedHashMap<>();
            for (KnowledgeChainStep step : stepMapper.selectList(new QueryWrapper<KnowledgeChainStep>()
                    .in("chain_id", ids).orderByAsc("step_no"))) {
                steps.computeIfAbsent(step.getChainId(), k -> new ArrayList<>()).add(step);
            }
            for (KnowledgeChain c : entry.getValue()) {
                List<KnowledgeChainStepSummary> stepList = steps.getOrDefault(c.getId(), List.of()).stream()
                        .map(s -> new KnowledgeChainStepSummary(s.getStepNo(), s.getAction(), s.getDescription(),
                                csvIds(s.getKnowledgeIds())))
                        .toList();
                out.add(new KnowledgeChainSummary(c.getId(), c.getChapterId(), c.getName(), c.getKind(),
                        c.getCoreQuestion(), c.getSummary(), c.getStepCount(), csvIds(c.getTopicIds()),
                        csvIds(c.getKnowledgeIds()), stepList));
            }
        }
        return out;
    }

    public List<KnowledgeChainSummary> listSummaries(Long userId, Long courseId, Long chapterId) {
        List<KnowledgeChain> chains = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId)
                .eq("deleted", 0).orderByAsc("kind").orderByAsc("id"));
        if (chains.isEmpty()) return List.of();
        List<Long> ids = chains.stream().map(KnowledgeChain::getId).toList();
        Map<Long, List<KnowledgeChainStep>> steps = new LinkedHashMap<>();
        for (KnowledgeChainStep step : stepMapper.selectList(new QueryWrapper<KnowledgeChainStep>()
                .in("chain_id", ids).orderByAsc("step_no"))) {
            steps.computeIfAbsent(step.getChainId(), k -> new ArrayList<>()).add(step);
        }
        List<KnowledgeChainSummary> out = new ArrayList<>();
        for (KnowledgeChain c : chains) {
            List<KnowledgeChainStepSummary> stepList = steps.getOrDefault(c.getId(), List.of()).stream()
                    .map(s -> new KnowledgeChainStepSummary(s.getStepNo(), s.getAction(), s.getDescription(),
                            csvIds(s.getKnowledgeIds())))
                    .toList();
            out.add(new KnowledgeChainSummary(c.getId(), c.getChapterId(), c.getName(), c.getKind(),
                    c.getCoreQuestion(), c.getSummary(), c.getStepCount(), csvIds(c.getTopicIds()),
                    csvIds(c.getKnowledgeIds()), stepList));
        }
        return out;
    }

    public Map<String, Object> summary(Long userId, Long courseId) {
        List<KnowledgeChain> chains = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("units", chains.size());
        out.put("chains", chains.stream().filter(c -> "CHAIN".equals(c.getKind())).count());
        out.put("points", chains.stream().filter(c -> "POINT".equals(c.getKind())).count());
        Map<Long, int[]> byChapter = new java.util.TreeMap<>();
        for (KnowledgeChain c : chains) {
            int[] counts = byChapter.computeIfAbsent(c.getChapterId(), k -> new int[2]);
            if ("CHAIN".equals(c.getKind())) counts[0]++; else counts[1]++;
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : byChapter.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("chapterId", e.getKey());
            row.put("chains", e.getValue()[0]);
            row.put("points", e.getValue()[1]);
            rows.add(row);
        }
        out.put("chapters", rows);
        return out;
    }

    private void save(Long userId, Long courseId, Long chapterId, List<ChainDraft> drafts) {
        List<KnowledgeChain> old = chainMapper.selectList(new QueryWrapper<KnowledgeChain>()
                .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId));
        if (!old.isEmpty()) {
            List<Long> oldIds = old.stream().map(KnowledgeChain::getId).toList();
            stepMapper.delete(new QueryWrapper<KnowledgeChainStep>().in("chain_id", oldIds));
            chainMapper.delete(new QueryWrapper<KnowledgeChain>()
                    .eq("user_id", userId).eq("course_id", courseId).eq("chapter_id", chapterId));
        }
        for (ChainDraft draft : drafts) {
            if (draft.name == null || draft.name.isBlank() || draft.steps.isEmpty()) continue;
            KnowledgeChain chain = new KnowledgeChain();
            chain.setUserId(userId);
            chain.setCourseId(courseId);
            chain.setChapterId(chapterId);
            chain.setName(truncate(draft.name, 120));
            chain.setKind("CHAIN".equals(draft.kind) ? "CHAIN" : "POINT");
            chain.setCoreQuestion(truncate(draft.coreQuestion, 500));
            chain.setSummary(truncate(draft.summary, 1000));
            chain.setStepCount(draft.steps.size());
            chain.setTopicIds(joinIds(draft.topicIds));
            chain.setKnowledgeIds(joinIds(draft.knowledgeIds));
            chain.setCreatedAt(LocalDateTime.now());
            chain.setDeleted(0L);
            chainMapper.insert(chain);
            for (StepDraft step : draft.steps) {
                KnowledgeChainStep row = new KnowledgeChainStep();
                row.setChainId(chain.getId());
                row.setStepNo(step.stepNo);
                row.setAction(truncate(step.action, 120));
                row.setDescription(truncate(step.description, 1000));
                row.setTopicIds(joinIds(step.topicIds));
                row.setKnowledgeIds(joinIds(step.knowledgeIds));
                row.setCreatedAt(LocalDateTime.now());
                stepMapper.insert(row);
            }
        }
    }

    private List<ChainDraft> parse(List<JsonNode> candidates, List<KnowledgeTopic> topics,
                                   Map<Long, List<Long>> membersByTopic,
                                   Map<Long, Knowledge> knowledgeById) {
        Set<Long> expectedTopics = topics.stream().map(KnowledgeTopic::getId).collect(Collectors.toSet());
        Map<Long, KnowledgeTopic> topicById = topics.stream().collect(Collectors.toMap(KnowledgeTopic::getId, t -> t));
        List<ChainDraft> units = new ArrayList<>();
        if (candidates == null) return units;
        for (JsonNode node : candidates) {
            String name = node.path("name").asText("").trim();
            if (name.isEmpty()) continue;
            List<StepDraft> steps = new ArrayList<>();
            int idx = 0;
            for (JsonNode s : node.path("steps")) {
                idx++;
                Set<Long> topicIds = new LinkedHashSet<>();
                for (JsonNode id : s.path("topicIds")) if (id.canConvertToLong() && expectedTopics.contains(id.asLong())) topicIds.add(id.asLong());
                Set<Long> knowledgeIds = new LinkedHashSet<>();
                for (JsonNode id : s.path("knowledgeIds")) {
                    if (!id.canConvertToLong()) continue;
                    long kid = id.asLong();
                    if (knowledgeById.containsKey(kid) && topicIds.stream().anyMatch(tid -> membersByTopic.getOrDefault(tid, List.of()).contains(kid))) {
                        knowledgeIds.add(kid);
                    }
                }
                if (topicIds.isEmpty() && !knowledgeIds.isEmpty()) {
                    for (KnowledgeTopic t : topics) {
                        if (membersByTopic.getOrDefault(t.getId(), List.of()).stream().anyMatch(knowledgeIds::contains)) topicIds.add(t.getId());
                    }
                }
                if (topicIds.isEmpty()) continue;
                if (knowledgeIds.isEmpty()) {
                    for (Long tid : topicIds) knowledgeIds.addAll(membersByTopic.getOrDefault(tid, List.of()));
                }
                String action = s.path("action").asText("").trim();
                String desc = s.path("description").asText("").trim();
                steps.add(new StepDraft(idx, action.isEmpty() ? "分析" : action,
                        desc.isEmpty() ? name : desc, new ArrayList<>(topicIds), new ArrayList<>(knowledgeIds)));
            }
            if (steps.isEmpty()) continue;
            Set<Long> unitTopics = new LinkedHashSet<>();
            Set<Long> unitKnowledge = new LinkedHashSet<>();
            for (StepDraft s : steps) {
                unitTopics.addAll(s.topicIds);
                unitKnowledge.addAll(s.knowledgeIds);
            }
            unitTopics.retainAll(expectedTopics);
            if (unitTopics.isEmpty()) continue;
            String kind = node.path("kind").asText("POINT").trim().toUpperCase();
            if (!"CHAIN".equals(kind)) kind = "POINT";
            if ("CHAIN".equals(kind) && steps.size() < 2) kind = "POINT";
            String core = node.path("coreQuestion").asText("").trim();
            String summary = node.path("summary").asText("").trim();
            KnowledgeTopic first = topicById.get(unitTopics.iterator().next());
            if (core.isEmpty()) core = "围绕「" + name + "」的思维路线";
            if (summary.isEmpty()) summary = first == null ? "" : first.getSummary();
            units.add(new ChainDraft(kind, name, core, summary == null ? "" : summary, steps,
                    new ArrayList<>(unitTopics), new ArrayList<>(unitKnowledge)));
        }
        return dedupeUnits(units, expectedTopics, membersByTopic);
    }

    /** 同一主题只能属于一个单元；同一单元内多条步骤可以引用同一主题。 */
    private List<ChainDraft> dedupeUnits(List<ChainDraft> units, Set<Long> expectedTopics,
                                         Map<Long, List<Long>> membersByTopic) {
        Set<Long> used = new HashSet<>();
        List<ChainDraft> out = new ArrayList<>();
        for (ChainDraft unit : units) {
            Set<Long> fresh = new LinkedHashSet<>();
            for (Long topic : unit.topicIds) {
                if (expectedTopics.contains(topic) && !used.contains(topic)) fresh.add(topic);
            }
            if (fresh.isEmpty()) continue;
            List<StepDraft> steps = new ArrayList<>();
            for (StepDraft step : unit.steps) {
                List<Long> stepTopics = step.topicIds.stream().filter(fresh::contains).distinct().toList();
                if (stepTopics.isEmpty()) continue;
                Set<Long> allowedKnowledge = new HashSet<>();
                for (Long topic : stepTopics) allowedKnowledge.addAll(membersByTopic.getOrDefault(topic, List.of()));
                List<Long> stepKnowledge = step.knowledgeIds.stream().filter(allowedKnowledge::contains).distinct().toList();
                if (stepKnowledge.isEmpty()) {
                    stepKnowledge = stepTopics.stream()
                            .flatMap(topic -> membersByTopic.getOrDefault(topic, List.of()).stream())
                            .distinct().toList();
                }
                steps.add(new StepDraft(step.stepNo, step.action, step.description,
                        new ArrayList<>(stepTopics), stepKnowledge));
            }
            if (steps.isEmpty()) continue;
            Set<Long> unitKnowledge = new LinkedHashSet<>();
            for (StepDraft step : steps) unitKnowledge.addAll(step.knowledgeIds);
            String kind = "CHAIN".equals(unit.kind) && steps.size() >= 2 ? "CHAIN" : "POINT";
            out.add(new ChainDraft(kind, unit.name, unit.coreQuestion, unit.summary, steps,
                    new ArrayList<>(fresh), new ArrayList<>(unitKnowledge)));
            used.addAll(fresh);
        }
        return out;
    }

    private List<Long> csvIds(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<Long> ids = new ArrayList<>();
        for (String s : text.split(",")) {
            try { if (!s.isBlank()) ids.add(Long.parseLong(s.trim())); } catch (Exception ignored) {}
        }
        return ids;
    }

    private String joinIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return "";
        return ids.stream().filter(java.util.Objects::nonNull).distinct().map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }

    private record StepDraft(int stepNo, String action, String description,
                             List<Long> topicIds, List<Long> knowledgeIds) {}
    private record ChainDraft(String kind, String name, String coreQuestion, String summary,
                              List<StepDraft> steps, List<Long> topicIds, List<Long> knowledgeIds) {}
}
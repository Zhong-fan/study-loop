package com.studyloop.practice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.Result;
import com.studyloop.contract.KnowledgeEvidence;
import com.studyloop.contract.KnowledgeSummary;
import com.studyloop.contract.KnowledgeTopicSummary;
import com.studyloop.contract.KnowledgeChainSummary;
import com.studyloop.contract.KnowledgeChainStepSummary;
import com.studyloop.practice.client.AiDraftClient;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.QuestionKnowledge;
import com.studyloop.practice.mapper.QuestionKnowledgeMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.practice.dto.QuestionDraftRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 按知识点批量出题：核心知识点 3 题，普通 2 题。
 * 一次最多 3 个知识点，避免同步请求撞上网关 120 秒。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class QuestionGenerateService {
    private static final Logger LOG = LoggerFactory.getLogger(QuestionGenerateService.class);

    private final ContentKnowledgeClient knowledgeClient;
    private final AiDraftClient aiDraftClient;
    private final QuestionDraftService draftService;
    private final ObjectMapper objectMapper;
    private final QuestionMapper questionMapper;
    private final QuestionKnowledgeMapper questionKnowledgeMapper;

    public QuestionGenerateService(ContentKnowledgeClient knowledgeClient, AiDraftClient aiDraftClient,
                                   QuestionDraftService draftService, ObjectMapper objectMapper,
                                   QuestionMapper questionMapper, QuestionKnowledgeMapper questionKnowledgeMapper) {
        this.knowledgeClient = knowledgeClient;
        this.aiDraftClient = aiDraftClient;
        this.draftService = draftService;
        this.objectMapper = objectMapper;
        this.questionMapper = questionMapper;
        this.questionKnowledgeMapper = questionKnowledgeMapper;
    }

    public Map<String, Object> generate(Long userId, Long courseId, int limit) {
        return generate(userId, courseId, limit, null);
    }

    public Map<String, Object> generate(Long userId, Long courseId, int limit, Long chapterId) {
        // limit <= 0 表示不设题量上限；本题量只约束单次生成，不应再悄悄截断为固定 60。
        int batch = limit <= 0 ? Integer.MAX_VALUE : limit;
        List<KnowledgeSummary> knowledge = knowledgeClient.byCourse(userId, courseId).getData();
        List<KnowledgeEvidence> evidence = knowledgeClient.evidence(userId, courseId).getData();
        if (knowledge == null || knowledge.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "这门课还没有知识点，先抽取知识点");
        }
        if (chapterId != null) {
            knowledge = knowledge.stream()
                    .filter(k -> chapterId.equals(k.chapterId()))
                    .collect(Collectors.toList());
        }
        if (knowledge.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "这一章还没有知识点，先抽取知识点");
        }

        // 只有真实来源能进入默认出题：老师提供（大纲/作业/实验/PPT/教材）。
        // 未确认来源和自己找的普通资料不自动出题，也不再生成没有来源的“拓展题”。
        TeacherScope teacher = teacherScope(userId, courseId);
        if (!teacher.hasTeacherScope()) {
            throw new BizException(ErrorCode.NOT_FOUND, "这门课还没有确认老师提供的资料，暂不自动出题");
        }
        if (teacher.knowledgeIds().isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "老师资料还没有抽出知识点，请先完成解析与知识点抽取");
        }
        knowledge = knowledge.stream()
                .filter(k -> teacher.knowledgeIds().contains(k.id()))
                .collect(Collectors.toList());
        if (knowledge.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "这一章没有老师内容范围内的知识点");
        }

        Map<Long, List<KnowledgeEvidence>> evidenceByKnowledge = (evidence == null ? List.<KnowledgeEvidence>of() : evidence)
                .stream()
                .filter(e -> e.knowledgeId() != null)
                .collect(Collectors.groupingBy(KnowledgeEvidence::knowledgeId));

        List<KnowledgeSummary> picked = new ArrayList<>(knowledge);
        picked.sort(Comparator
                .comparingInt((KnowledgeSummary k) -> teacher.rank(k.id()))
                .thenComparingInt((KnowledgeSummary k) -> -importance(k))
                .thenComparingLong(KnowledgeSummary::id));

        int saved = 0;
        int failed = 0;
        int usedKnowledge = 0;
        int skippedCovered = 0;
        List<String> errors = new ArrayList<>();
        Map<String, Integer> types = new LinkedHashMap<>();
        Set<Long> coveredBefore = coveredKnowledgeIds(userId, courseId, chapterId);

        for (KnowledgeSummary k : picked) {
            if (usedKnowledge >= batch) {
                break;
            }
            Long knowledgeId = k.id();
            if (coveredBefore.contains(knowledgeId)) {
                skippedCovered++;
                continue;
            }
            List<KnowledgeEvidence> ev = evidenceByKnowledge.getOrDefault(knowledgeId, List.of());
            if (ev.isEmpty()) {
                continue;
            }
            int typeIndex = usedKnowledge;
            usedKnowledge++;
            String questionType = chooseType(k.type(), typeIndex);
            // 每个知识点先只生成 1 题：覆盖优先，避免多题 JSON 被截断
            int count = 1;

            Long materialId = resolveMaterialId(ev, List.of(knowledgeId), Map.of(knowledgeId, k));
            if (materialId == null) {
                failed++;
                errors.add(k.name() + "：缺少来源资料");
                continue;
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", questionType);
            payload.put("count", count);
            payload.put("bloomTarget", importance(k) >= 4 ? "UNDERSTAND,APPLY" : "REMEMBER,UNDERSTAND");
            payload.put("materialId", materialId);
            payload.put("knowledge", List.of(Map.of("id", knowledgeId, "name", k.name())));
            List<Map<String, Object>> evPayload = new ArrayList<>();
            StringBuilder sourceContext = new StringBuilder();
            for (KnowledgeEvidence e : ev.stream().limit(3).toList()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("knowledgeId", knowledgeId);
                item.put("page", e.pageNo());
                item.put("quote", e.quote());
                item.put("signal", e.signalType() == null ? "OUTLINE" : e.signalType());
                evPayload.add(item);
                String pageText = e.pageText();
                if (pageText != null && !pageText.isBlank()) {
                    if (!sourceContext.isEmpty()) {
                        sourceContext.append("\n\n");
                    }
                    sourceContext.append("【第 ").append(e.pageNo()).append(" 页】\n").append(pageText);
                }
            }
            payload.put("evidence", evPayload);
            if (!sourceContext.isEmpty()) {
                String context = sourceContext.toString();
                payload.put("sourceContext", context.length() > 12000 ? context.substring(0, 12000) : context);
            }

            List<JsonNode> drafts;
            try {
                drafts = generateDraftsOrThrow(userId, payload);
            } catch (Exception e) {
                failed++;
                errors.add(k.name() + "：" + shortMessage(e.getMessage() == null ? "AI 调用失败" : e.getMessage()));
                continue;
            }
            if ((drafts == null || drafts.isEmpty()) && !"SINGLE".equals(questionType)) {
                // 长答案/代码题失败时退回单选，至少不空手而归
                payload.put("type", "SINGLE");
                payload.put("count", 1);
                try {
                    drafts = generateDraftsOrThrow(userId, payload);
                } catch (Exception ignored) {
                    drafts = null;
                }
                if (drafts != null && !drafts.isEmpty()) {
                    questionType = "SINGLE";
                }
            }
            if (drafts == null || drafts.isEmpty()) {
                failed++;
                errors.add(k.name() + "：没有合格题目");
                continue;
            }

            List<QuestionDraftRequest> requests = objectMapper.convertValue(
                    drafts, new TypeReference<List<QuestionDraftRequest>>() { });
            for (QuestionDraftRequest request : requests) {
                try {
                    int added = draftService.save(userId, courseId, k.chapterId(), List.of(request)).size();
                    saved += added;
                    types.merge(request.getType() == null ? "SINGLE" : request.getType(), added, Integer::sum);
                } catch (Exception e) {
                    failed++;
                    errors.add(k.name() + "：" + shortMessage(e.getMessage()));
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("knowledge", usedKnowledge);
        result.put("questions", saved);
        result.put("failed", failed);
        result.put("types", types);
        result.put("errors", errors.stream().limit(5).toList());
        Set<Long> targetIds = knowledge.stream().map(KnowledgeSummary::id).collect(Collectors.toSet());
        Set<Long> coveredAfter = coveredKnowledgeIds(userId, courseId, chapterId);
        int coveredTarget = (int) targetIds.stream().filter(coveredAfter::contains).count();
        result.put("teacherTotal", targetIds.size());
        result.put("covered", coveredTarget);
        result.put("skippedCovered", skippedCovered);
        return result;
    }

    /** 后台老师内容范围：所有老师提供资料 + 大纲，按 大纲 > 作业/实验 > PPT 排序。 */
    private TeacherScope teacherScope(Long userId, Long courseId) {
        try {
            Result<Map<String, Object>> response = knowledgeClient.teacherScope(userId, courseId);
            Map<String, Object> data = response == null ? null : response.getData();
            if (data == null) {
                return TeacherScope.none();
            }
            boolean hasTeacherScope = Boolean.TRUE.equals(data.get("hasTeacherScope"));
            Set<Long> ids = longSet(data.get("knowledgeIds"));
            List<Long> priority = longList(data.get("priorityKnowledgeIds"));
            return new TeacherScope(hasTeacherScope, ids, priority);
        } catch (Exception e) {
            LOG.warn("读取老师内容范围失败 userId={} courseId={}: {}", userId, courseId, e.getMessage());
            return TeacherScope.none();
        }
    }

    private Set<Long> longSet(Object value) {
        Set<Long> result = new HashSet<>();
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

    private record TeacherScope(boolean hasTeacherScope, Set<Long> knowledgeIds, List<Long> priorityKnowledgeIds) {
        static TeacherScope none() {
            return new TeacherScope(false, Set.of(), List.of());
        }

        int rank(Long knowledgeId) {
            int index = priorityKnowledgeIds.indexOf(knowledgeId);
            return index < 0 ? Integer.MAX_VALUE : index;
        }
    }

    /** 归并主题出题：一个主题一题，题目覆盖主题下多个原始知识点。 */
    private Map<String, Object> generateByTopics(Long userId, Long courseId, Long chapterId, int batch,
                                                 List<KnowledgeSummary> knowledge,
                                                 List<KnowledgeEvidence> evidence,
                                                 List<KnowledgeTopicSummary> topics) {
        Map<Long, KnowledgeSummary> knowledgeById = knowledge.stream()
                .collect(Collectors.toMap(KnowledgeSummary::id, k -> k, (a, b) -> a));
        Map<Long, List<KnowledgeEvidence>> evidenceByKnowledge = (evidence == null ? List.<KnowledgeEvidence>of() : evidence)
                .stream().filter(e -> e.knowledgeId() != null)
                .collect(Collectors.groupingBy(KnowledgeEvidence::knowledgeId));
        Set<Long> coveredKnowledge = coveredKnowledgeIds(userId, courseId, chapterId);
        int saved = 0;
        int failed = 0;
        int used = 0;
        int skippedCovered = 0;
        List<String> errors = new ArrayList<>();
        Map<String, Integer> types = new LinkedHashMap<>();
        for (KnowledgeTopicSummary topic : topics) {
            if (used >= batch) break;
            List<Long> members = topic.memberIds() == null ? List.of() : topic.memberIds();
            if (members.isEmpty()) continue;
            // 重试只补未覆盖主题：已出过题的主题不再重复调用 AI。
            if (members.stream().anyMatch(coveredKnowledge::contains)) {
                skippedCovered++;
                continue;
            }
            List<KnowledgeEvidence> ev = new ArrayList<>();
            for (Long member : members) ev.addAll(evidenceByKnowledge.getOrDefault(member, List.of()));
            // 没有证据的教学主题仍要出题，用主题名+成员名作为上下文，避免覆盖率永远补不齐
            used++;
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "SINGLE");
            payload.put("count", 1);
            payload.put("bloomTarget", "UNDERSTAND,APPLY");
            payload.put("topic", topic.name());
            payload.put("topicSummary", topic.summary() == null ? "" : topic.summary());
            List<Map<String, Object>> refs = new ArrayList<>();
            for (Long member : members) {
                KnowledgeSummary k = knowledgeById.get(member);
                if (k != null) refs.add(Map.of("id", member, "name", k.name()));
            }
            if (refs.isEmpty()) continue;
            payload.put("knowledge", refs);
            List<Map<String, Object>> evPayload = new ArrayList<>();
            StringBuilder sourceContext = new StringBuilder();
            for (KnowledgeEvidence e : ev.stream().limit(4).toList()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("knowledgeId", e.knowledgeId());
                item.put("page", e.pageNo());
                item.put("quote", e.quote());
                item.put("signal", e.signalType() == null ? "OUTLINE" : e.signalType());
                evPayload.add(item);
                String pageText = e.pageText();
                if (pageText != null && !pageText.isBlank()) {
                    if (!sourceContext.isEmpty()) sourceContext.append("\n\n");
                    sourceContext.append("【第 ").append(e.pageNo()).append(" 页】\n").append(pageText);
                }
            }
            payload.put("evidence", evPayload);
            if (sourceContext.isEmpty()) {
                StringBuilder names = new StringBuilder();
                for (Map<String, Object> ref : refs) {
                    if (!names.isEmpty()) names.append("、");
                    names.append(ref.get("name"));
                }
                sourceContext.append("主题：").append(topic.name()).append("。相关知识点：").append(names);
            }
            if (!sourceContext.isEmpty()) {
                String context = sourceContext.toString();
                payload.put("sourceContext", context.length() > 12000 ? context.substring(0, 12000) : context);
            }
            Long materialId = resolveMaterialId(ev, members, knowledgeById);
            if (materialId == null) {
                failed++;
                errors.add(topic.name() + "：缺少来源资料");
                continue;
            }
            payload.put("materialId", materialId);
            List<JsonNode> drafts;
            try {
                drafts = generateDraftsOrThrow(userId, payload);
            } catch (Exception e) {
                failed++;
                errors.add(topic.name() + "：" + shortMessage(e.getMessage() == null ? "AI 调用失败" : e.getMessage()));
                continue;
            }
            if (drafts == null || drafts.isEmpty()) {
                failed++;
                errors.add(topic.name() + "：没有合格题目");
                continue;
            }
            List<QuestionDraftRequest> requests = objectMapper.convertValue(
                    drafts, new TypeReference<List<QuestionDraftRequest>>() { });
            for (QuestionDraftRequest request : requests) {
                if (request.getKnowledge() == null || request.getKnowledge().isEmpty()) {
                    QuestionDraftRequest.KnowledgeRef primary = new QuestionDraftRequest.KnowledgeRef();
                    primary.setKnowledgeId(members.get(0));
                    primary.setRole("PRIMARY");
                    primary.setWeight(1.0);
                    request.setKnowledge(List.of(primary));
                }
                try {
                    int added = draftService.save(userId, courseId, chapterId, List.of(request)).size();
                    saved += added;
                    types.merge(request.getType() == null ? "SINGLE" : request.getType(), added, Integer::sum);
                } catch (Exception e) {
                    failed++;
                    errors.add(topic.name() + "：" + shortMessage(e.getMessage()));
                }
            }
        }
        int covered = countCoveredTopics(userId, courseId, chapterId, topics);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("knowledge", used);
        result.put("questions", saved);
        result.put("topics", topics.size());
        result.put("covered", covered);
        result.put("skippedCovered", skippedCovered);
        result.put("failed", failed);
        result.put("types", types);
        result.put("errors", errors.stream().limit(5).toList());
        return result;
    }

    /** 知识串 → 综合主观题；单点/主题题目仍走客观题，二者分轨。 */
    private int generateByChains(Long userId, Long courseId, Long chapterId,
                                 List<KnowledgeChainSummary> chains, List<KnowledgeSummary> knowledge,
                                 List<KnowledgeEvidence> evidence) {
        Map<Long, KnowledgeSummary> knowledgeById = knowledge.stream()
                .collect(Collectors.toMap(KnowledgeSummary::id, k -> k, (a, b) -> a));
        Map<Long, List<KnowledgeEvidence>> evidenceByKnowledge = (evidence == null ? List.<KnowledgeEvidence>of() : evidence)
                .stream().filter(e -> e.knowledgeId() != null)
                .collect(Collectors.groupingBy(KnowledgeEvidence::knowledgeId));
        int saved = 0;
        for (KnowledgeChainSummary chain : chains) {
            if (!"CHAIN".equals(chain.kind()) || chain.knowledgeIds() == null || chain.knowledgeIds().isEmpty()) continue;
            long exists = questionMapper.selectCount(new QueryWrapper<Question>()
                    .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0)
                    .eq("review_status", "ACCEPTED").eq("chain_id", chain.id()));
            if (exists > 0) continue;
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "SUBJECTIVE");
            payload.put("count", 1);
            payload.put("bloomTarget", "APPLY,ANALYZE");
            payload.put("topic", chain.name());
            payload.put("topicSummary", chain.summary() == null ? "" : chain.summary());
            payload.put("chain", Map.of(
                    "name", chain.name(),
                    "coreQuestion", chain.coreQuestion() == null ? "" : chain.coreQuestion(),
                    "steps", chain.steps() == null ? List.of() : chain.steps().stream().map(s -> Map.of(
                            "step", s.step(),
                            "action", s.action() == null ? "" : s.action(),
                            "description", s.description() == null ? "" : s.description()
                    )).toList()
            ));
            List<Map<String, Object>> refs = new ArrayList<>();
            List<Map<String, Object>> evPayload = new ArrayList<>();
            StringBuilder context = new StringBuilder();
            boolean first = true;
            Long materialId = null;
            for (Long kid : chain.knowledgeIds()) {
                KnowledgeSummary k = knowledgeById.get(kid);
                if (k == null) continue;
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("id", kid);
                ref.put("name", k.name());
                ref.put("role", first ? "PRIMARY" : "RELATED");
                ref.put("weight", first ? 1.0 : 0.5);
                refs.add(ref);
                first = false;
                for (KnowledgeEvidence e : evidenceByKnowledge.getOrDefault(kid, List.of()).stream().limit(1).toList()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("knowledgeId", kid);
                    item.put("page", e.pageNo());
                    item.put("quote", e.quote());
                    item.put("signal", e.signalType() == null ? "OUTLINE" : e.signalType());
                    evPayload.add(item);
                    if (materialId == null && e.materialId() != null) materialId = e.materialId();
                    if (e.pageText() != null && !e.pageText().isBlank()) {
                        if (!context.isEmpty()) context.append("\n\n");
                        context.append("【第 ").append(e.pageNo()).append(" 页】\n").append(e.pageText());
                    }
                }
            }
            if (refs.isEmpty()) continue;
            if (materialId == null) materialId = resolveMaterialId(List.of(), chain.knowledgeIds(), knowledgeById);
            if (materialId == null) {
                LOG.warn("知识串缺少来源资料，跳过出题 chainId={} name={}", chain.id(), chain.name());
                continue;
            }
            payload.put("materialId", materialId);
            StringBuilder outline = new StringBuilder();
            outline.append("知识串：").append(chain.name()).append("\n");
            if (chain.coreQuestion() != null) outline.append("核心问题：").append(chain.coreQuestion()).append("\n");
            if (chain.steps() != null) {
                for (KnowledgeChainStepSummary step : chain.steps()) {
                    outline.append(step.step()).append(". ").append(step.action()).append("：")
                            .append(step.description()).append("\n");
                }
            }
            if (context.isEmpty()) context.append(outline);
            payload.put("knowledge", refs);
            payload.put("evidence", evPayload);
            payload.put("sourceContext", context.length() > 12000 ? context.substring(0, 12000) : context.toString());
            int chainSaved = 0;
            for (String questionType : List.of("SUBJECTIVE", "SINGLE")) {
                payload.put("type", questionType);
                List<JsonNode> drafts;
                try {
                    drafts = generateDraftsOrThrow(userId, payload);
                } catch (Exception e) {
                    LOG.warn("知识串出题 AI 失败 type={} chainId={} name={}: {}", questionType, chain.id(), chain.name(), e.getMessage());
                    continue;
                }
                if (drafts == null || drafts.isEmpty()) {
                    LOG.warn("知识串出题没有合格草稿 type={} chainId={} name={}", questionType, chain.id(), chain.name());
                    continue;
                }
                List<QuestionDraftRequest> requests = objectMapper.convertValue(
                        drafts, new TypeReference<List<QuestionDraftRequest>>() { });
                for (QuestionDraftRequest request : requests) {
                    if (request.getKnowledge() == null || request.getKnowledge().isEmpty()) {
                        List<QuestionDraftRequest.KnowledgeRef> refObjects = new ArrayList<>();
                        for (Map<String, Object> ref : refs) {
                            QuestionDraftRequest.KnowledgeRef kr = new QuestionDraftRequest.KnowledgeRef();
                            kr.setKnowledgeId(((Number) ref.get("id")).longValue());
                            kr.setRole(String.valueOf(ref.get("role")));
                            kr.setWeight(((Number) ref.get("weight")).doubleValue());
                            refObjects.add(kr);
                        }
                        request.setKnowledge(refObjects);
                    }
                    request.setType(questionType);
                    try {
                        List<Long> ids = draftService.save(userId, courseId, chapterId, List.of(request));
                        for (Long id : ids) {
                            Question patch = new Question();
                            patch.setId(id);
                            patch.setChainId(chain.id());
                            patch.setChainName(chain.name());
                            questionMapper.updateById(patch);
                        }
                        chainSaved += ids.size();
                    } catch (Exception e) {
                        LOG.warn("知识串题目保存失败 type={} chainId={} name={}: {}", questionType, chain.id(), chain.name(), e.getMessage());
                    }
                }
                if (chainSaved > 0) break;
            }
            if (chainSaved == 0) {
                LOG.warn("知识串最终未生成题目 chainId={} name={}", chain.id(), chain.name());
            } else {
                saved += chainSaved;
            }
        }
        return saved;
    }

    /** 统计该章已验收题实际覆盖的主题数，而不是只看到本次新增题数。 */
    private int countCoveredTopics(Long userId, Long courseId, Long chapterId,
                                   List<KnowledgeTopicSummary> topics) {
        Set<Long> coveredKnowledge = coveredKnowledgeIds(userId, courseId, chapterId);
        int covered = 0;
        for (KnowledgeTopicSummary topic : topics) {
            List<Long> members = topic.memberIds() == null ? List.of() : topic.memberIds();
            if (members.stream().anyMatch(coveredKnowledge::contains)) covered++;
        }
        return covered;
    }

    /** 当前章节已被已入库题目覆盖的知识点集合（主知识点与关联知识点都算）。 */
    private Set<Long> coveredKnowledgeIds(Long userId, Long courseId, Long chapterId) {
        List<Question> questions = questionMapper.selectList(new QueryWrapper<Question>()
                .eq("user_id", userId).eq("course_id", courseId)
                .eq(chapterId != null, "chapter_id", chapterId)
                .eq("review_status", "ACCEPTED").eq("deleted", 0));
        if (questions.isEmpty()) return Set.of();
        List<Long> ids = questions.stream().map(Question::getId).toList();
        Set<Long> coveredKnowledge = new HashSet<>();
        for (Question q : questions) {
            if (q.getKnowledgeId() != null) coveredKnowledge.add(q.getKnowledgeId());
        }
        List<QuestionKnowledge> links = questionKnowledgeMapper.selectList(new QueryWrapper<QuestionKnowledge>()
                .in("question_id", ids));
        for (QuestionKnowledge link : links) {
            if (link.getKnowledgeId() != null) coveredKnowledge.add(link.getKnowledgeId());
        }
        return coveredKnowledge;
    }

    /** 优先用证据自身的来源资料，退回知识点归属资料；拿不到就不生成，避免落成错误的 material_id=1。 */
    private Long resolveMaterialId(List<KnowledgeEvidence> evidences, List<Long> memberIds,
                                   Map<Long, KnowledgeSummary> knowledgeById) {
        if (evidences != null) {
            for (KnowledgeEvidence e : evidences) {
                if (e.materialId() != null) return e.materialId();
            }
        }
        if (memberIds != null) {
            for (Long id : memberIds) {
                KnowledgeSummary k = knowledgeById.get(id);
                if (k != null && k.materialId() != null) return k.materialId();
            }
        }
        return null;
    }

    /** 按知识点类型轮换题型，保证一次批量不是清一色单选 */
    private List<JsonNode> generateDraftsOrThrow(Long userId, Map<String, Object> payload) {
        Result<List<JsonNode>> result = aiDraftClient.generateDrafts(userId, payload);
        if (result == null) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "AI 出题服务没有返回结果");
        }
        if (result.getCode() != 0) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    result.getMessage() == null ? "AI 出题失败" : result.getMessage());
        }
        return result.getData();
    }

    private String chooseType(String kind, int index) {
        if (kind == null || kind.isBlank()) {
            kind = "CONCEPT";
        }
        if ("SKILL".equalsIgnoreCase(kind)) {
            return index % 2 == 0 ? "BLANK" : "CODE";
        }
        if ("CASE".equalsIgnoreCase(kind)) {
            return index % 2 == 0 ? "SUBJECTIVE" : "COMPOSITE";
        }
        return switch (index % 4) {
            case 1 -> "JUDGE";
            case 2 -> "BLANK";
            case 3 -> "MULTIPLE";
            default -> "SINGLE";
        };
    }

    private int importance(KnowledgeSummary k) {
        return k.importance() == null ? 3 : k.importance();
    }

    private String shortMessage(String message) {
        if (message == null) {
            return "保存失败";
        }
        return message.length() > 60 ? message.substring(0, 60) : message;
    }

    private int intValue(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }
}

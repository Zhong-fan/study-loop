package com.studyloop.practice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.practice.client.AiDraftClient;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.dto.QuestionDraftRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 按知识点批量出题：核心知识点 3 题，普通 2 题。
 * 一次最多 3 个知识点，避免同步请求撞上网关 120 秒。
 */
@Service
public class QuestionGenerateService {

    private final ContentKnowledgeClient knowledgeClient;
    private final AiDraftClient aiDraftClient;
    private final QuestionDraftService draftService;
    private final ObjectMapper objectMapper;

    public QuestionGenerateService(ContentKnowledgeClient knowledgeClient, AiDraftClient aiDraftClient,
                                   QuestionDraftService draftService, ObjectMapper objectMapper) {
        this.knowledgeClient = knowledgeClient;
        this.aiDraftClient = aiDraftClient;
        this.draftService = draftService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> generate(Long userId, Long courseId, int limit) {
        int batch = Math.max(1, Math.min(limit, 3));
        List<Map<String, Object>> knowledge = knowledgeClient.byCourse(userId, courseId).getData();
        List<Map<String, Object>> evidence = knowledgeClient.evidence(userId, courseId).getData();
        if (knowledge == null || knowledge.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "这门课还没有知识点，先抽取知识点");
        }

        Map<Long, List<Map<String, Object>>> evidenceByKnowledge = (evidence == null ? List.<Map<String, Object>>of() : evidence)
                .stream()
                .filter(e -> e.get("knowledgeId") != null)
                .collect(Collectors.groupingBy(e -> ((Number) e.get("knowledgeId")).longValue()));

        List<Map<String, Object>> picked = new ArrayList<>(knowledge);
        picked.sort(Comparator
                .comparingInt((Map<String, Object> k) -> -importance(k))
                .thenComparingLong(k -> ((Number) k.get("id")).longValue()));

        int saved = 0;
        int failed = 0;
        int usedKnowledge = 0;
        List<String> errors = new ArrayList<>();
        Map<String, Integer> types = new LinkedHashMap<>();

        for (Map<String, Object> k : picked) {
            if (usedKnowledge >= batch) {
                break;
            }
            Long knowledgeId = ((Number) k.get("id")).longValue();
            List<Map<String, Object>> ev = evidenceByKnowledge.getOrDefault(knowledgeId, List.of());
            if (ev.isEmpty()) {
                continue;
            }
            int typeIndex = usedKnowledge;
            usedKnowledge++;
            String questionType = chooseType(k, typeIndex);
            int count = "SUBJECTIVE".equals(questionType) || "CODE".equals(questionType)
                    ? 1
                    : (importance(k) >= 4 ? 3 : 2);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", questionType);
            payload.put("count", count);
            payload.put("bloomTarget", importance(k) >= 4 ? "UNDERSTAND,APPLY" : "REMEMBER,UNDERSTAND");
            payload.put("materialId", k.get("materialId"));
            payload.put("knowledge", List.of(Map.of("id", knowledgeId, "name", k.get("name"))));
            List<Map<String, Object>> evPayload = new ArrayList<>();
            for (Map<String, Object> e : ev.stream().limit(3).toList()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("knowledgeId", knowledgeId);
                item.put("page", e.get("pageNo"));
                item.put("quote", e.get("quote"));
                item.put("signal", e.get("signalType") == null ? "OUTLINE" : e.get("signalType"));
                evPayload.add(item);
            }
            payload.put("evidence", evPayload);

            List<JsonNode> drafts;
            try {
                drafts = aiDraftClient.generateDrafts(userId, payload).getData();
            } catch (Exception e) {
                failed++;
                errors.add(k.get("name") + "：AI 调用失败");
                continue;
            }
            if ((drafts == null || drafts.isEmpty()) && !"SINGLE".equals(questionType)) {
                // 长答案/代码题失败时退回单选，至少不空手而归
                payload.put("type", "SINGLE");
                payload.put("count", importance(k) >= 4 ? 3 : 2);
                try {
                    drafts = aiDraftClient.generateDrafts(userId, payload).getData();
                } catch (Exception ignored) {
                    drafts = null;
                }
                if (drafts != null && !drafts.isEmpty()) {
                    questionType = "SINGLE";
                }
            }
            if (drafts == null || drafts.isEmpty()) {
                failed++;
                errors.add(k.get("name") + "：没有合格题目");
                continue;
            }

            List<QuestionDraftRequest> requests = objectMapper.convertValue(
                    drafts, new TypeReference<List<QuestionDraftRequest>>() { });
            for (QuestionDraftRequest request : requests) {
                try {
                    int added = draftService.save(userId, courseId,
                            k.get("chapterId") == null ? null : ((Number) k.get("chapterId")).longValue(),
                            List.of(request)).size();
                    saved += added;
                    types.merge(request.getType() == null ? "SINGLE" : request.getType(), added, Integer::sum);
                } catch (Exception e) {
                    failed++;
                    errors.add(k.get("name") + "：" + shortMessage(e.getMessage()));
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("knowledge", usedKnowledge);
        result.put("questions", saved);
        result.put("failed", failed);
        result.put("types", types);
        result.put("errors", errors.stream().limit(5).toList());
        return result;
    }

    /** 按知识点类型轮换题型，保证一次批量不是清一色单选 */
    private String chooseType(Map<String, Object> k, int index) {
        String kind = String.valueOf(k.getOrDefault("type", "CONCEPT"));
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

    private int importance(Map<String, Object> k) {
        Object value = k.get("importance");
        return value instanceof Number n ? n.intValue() : 3;
    }

    private String shortMessage(String message) {
        if (message == null) {
            return "保存失败";
        }
        return message.length() > 60 ? message.substring(0, 60) : message;
    }
}

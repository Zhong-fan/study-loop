package com.studyloop.ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.ai.client.LlmClient;
import com.studyloop.ai.config.AiProperties;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 从课件里抽取考核方案：期末占比、成绩组成、考试题型/分值。
 * 抽不到返回 {"found": false}，由 content-service 落默认方案。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class AssessmentExtractServiceImpl {

    private static final String SYSTEM_PROMPT = """
            你是课程考核方案抽取器。只输出 JSON 对象，不要解释，不要 markdown 代码块。
            只根据原文，找不到就输出 {"found": false}。
            """;

    private final LlmClient llmClient;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    public AssessmentExtractServiceImpl(LlmClient llmClient, AiProperties properties, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public JsonNode extract(Map<String, Object> body) {
        if (!properties.usable()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 未配置，无法抽取考核方案");
        }
        Object pages = body.get("pages");
        if (!(pages instanceof List<?> list) || list.isEmpty()) {
            return objectMapper.createObjectNode().put("found", false);
        }
        StringBuilder text = new StringBuilder();
        for (Object item : list) {
            if (item instanceof Map<?, ?> page) {
                text.append("【第 ").append(page.get("page")).append(" 页】\n")
                        .append(page.get("text")).append("\n\n");
            }
        }

        String prompt = """
                从下面课件原文里抽取课程考核方案，输出一个 JSON 对象：
                {
                  "found": true,
                  "finalExamWeight": 60,
                  "components": [
                    {"name": "平时参与", "weight": 10, "type": "USUAL"},
                    {"name": "练习+实验", "weight": 30, "type": "LAB"},
                    {"name": "期末考核", "weight": 60, "type": "FINAL"}
                  ],
                  "finalExam": {
                    "format": "闭卷",
                    "durationMinutes": 120,
                    "subComponents": [
                      {"name": "分组项目", "weight": 50, "type": "PROJECT"},
                      {"name": "试卷考试", "weight": 50, "type": "EXAM"}
                    ],
                    "questionTypes": [
                      {"type": "SINGLE", "count": 20, "score": 2},
                      {"type": "MULTIPLE", "count": 10, "score": 3},
                      {"type": "JUDGE", "count": 10, "score": 1},
                      {"type": "SHORT", "count": 2, "score": 10}
                    ]
                  },
                  "evidence": {"page": 7, "quote": "考核方式 平时参与：10%% ..."},
                  "confidence": 0.95
                }

                规则：
                - 权重必须是百分数，components 合计 100；
                - 只写原文里出现的数字和名称，不要编造；
                - 找不到考核/成绩构成就输出 {"found": false}；
                - 原文：
                %s
                """.formatted(text);

        try {
            String content = llmClient.chat(SYSTEM_PROMPT, prompt);
            String json = stripFence(content);
            JsonNode node = objectMapper.readTree(json);
            if (!node.isObject()) {
                return objectMapper.createObjectNode().put("found", false);
            }
            return node;
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "考核方案抽取失败：" + e.getMessage());
        }
    }

    private String stripFence(String content) {
        String text = content == null ? "" : content.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }
}

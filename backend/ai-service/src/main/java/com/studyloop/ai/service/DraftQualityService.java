package com.studyloop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studyloop.ai.client.LlmClient;
import com.studyloop.ai.config.AiProperties;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目独立质检。
 * <p>
 * 关键：这里故意<b>不传原文</b>，只把题干、选项、答案交给另一个模型。
 * 它模拟的是“没看过资料的学生”，用来拦掉必须翻原文才能做的题。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class DraftQualityService {

    private static final Logger LOG = LoggerFactory.getLogger(DraftQualityService.class);

    private static final String SYSTEM_PROMPT = """
            你是一名严格的题目质检员。你看不到原始资料，只能看题干、选项、答案和解析。
            你的任务不是解题，而是判断：一个没看过资料的学生，能否仅凭题干作答。
            你只输出 JSON 数组，不要解释，不要 markdown 代码块。
            """;

    private final LlmClient llmClient;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    public DraftQualityService(LlmClient llmClient, AiProperties properties, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * 返回通过质检的题目；如果整批都不合格，返回 rejected 原因供上层重试。
     */
    public Result review(List<JsonNode> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return new Result(List.of(), List.of("没有可质检的题目"));
        }
        if (!properties.usable()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 未配置，无法质检");
        }

        String prompt = buildPrompt(drafts);
        List<String> errors = List.of();
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String content = llmClient.chat(SYSTEM_PROMPT, prompt + retryHint(errors), 1600);
                JsonNode root = objectMapper.readTree(stripFence(content));
                if (!root.isArray()) {
                    errors = List.of("质检结果必须是数组");
                    continue;
                }
                if (root.size() != drafts.size()) {
                    errors = List.of("质检条数与题目数不一致");
                    continue;
                }

                List<JsonNode> accepted = new ArrayList<>();
                List<String> rejected = new ArrayList<>();
                boolean invalid = false;
                for (int i = 0; i < drafts.size(); i++) {
                    JsonNode review = root.get(i);
                    if (!(review instanceof ObjectNode item)) {
                        invalid = true;
                        rejected.add("第 " + (i + 1) + " 题：质检项不是对象");
                        continue;
                    }
                    int index = item.path("index").asInt(-1);
                    if (index != i + 1) {
                        invalid = true;
                        rejected.add("第 " + (i + 1) + " 题：质检序号不正确");
                        continue;
                    }
                    if (!item.path("pass").asBoolean(false)) {
                        rejected.add("第 " + (i + 1) + " 题：" + reasonText(item));
                        continue;
                    }
                    JsonNode checks = item.path("checks");
                    if (checks.isObject()) {
                        for (String key : List.of("self_contained", "answer_unique",
                                "conditions_complete", "not_memorizing_title")) {
                            if (checks.has(key) && !checks.path(key).asBoolean(false)) {
                                invalid = true;
                                rejected.add("第 " + (i + 1) + " 题：质检项 " + key + " 未通过");
                                break;
                            }
                        }
                    }
                    accepted.add(drafts.get(i));
                }

                // 逐题保留：合格项照常入库，不合格项只记录原因，不能因为一题拖垮整批。
                if (!accepted.isEmpty()) {
                    return new Result(accepted, rejected);
                }
                errors = rejected.isEmpty() ? List.of("质检未通过") : rejected;
                LOG.warn("题目质检第 {} 次未通过 {} 条", attempt, errors.size());
            } catch (Exception e) {
                errors = List.of(e.getMessage() == null ? "未知错误" : e.getMessage());
                LOG.warn("题目质检第 {} 次失败: {}", attempt, errors);
            }
        }
        throw new BizException(ErrorCode.SYSTEM_ERROR, "题目质检失败：" + String.join("; ", errors));
    }

    private String buildPrompt(List<JsonNode> drafts) {
        ArrayNode payload = objectMapper.createArrayNode();
        for (int i = 0; i < drafts.size(); i++) {
            JsonNode draft = drafts.get(i);
            ObjectNode item = objectMapper.createObjectNode();
            item.put("index", i + 1);
            copyText(draft, item, "type");
            copyText(draft, item, "stem");
            copyText(draft, item, "answer");
            copyText(draft, item, "explain");
            if (draft.path("options").isArray()) {
                item.set("options", draft.path("options"));
            }
            payload.add(item);
        }

        return """
                下面是 %d 道题。你看不到原始资料，只能根据题干、选项、答案判断。
                请逐题检查：
                1. self_contained：题干是否包含作答所需的全部背景、定义、条件、数据？出现「原文/课程文件/第X页/如图/上述材料」直接 false。
                2. conditions_complete：学生是否不需要任何题外知识就能作答？
                3. answer_unique：答案是否唯一、能被题干推出？选择题选项是否同质、错误明确？
                4. not_memorizing_title：是否只是在考知识点名称/章节编号，而不是理解或应用？
                5. 对主观题，检查题干是否明确要求、评分点是否可核对；对选择题，检查是否正好 4 个选项。

                只输出 JSON 数组，长度必须等于题目数，顺序与题目 index 一致：
                [
                  {
                    "index": 1,
                    "pass": true,
                    "checks": {
                      "self_contained": true,
                      "conditions_complete": true,
                      "answer_unique": true,
                      "not_memorizing_title": true
                    },
                    "reasons": []
                  }
                ]

                规则：
                - 任何一项 false，pass 必须为 false；
                - reasons 用一句中文写清缺什么；
                - 不要因为“知识点正确”就放行，必须能仅凭题干作答；
                - 不要输出题目原文之外的解释。

                题目：
                %s
                """.formatted(drafts.size(), payload.toPrettyString());
    }

    private void copyText(JsonNode source, ObjectNode target, String field) {
        JsonNode value = source.path(field);
        if (value.isTextual()) {
            target.put(field, value.asText());
        } else if (value.isArray()) {
            target.set(field, value);
        }
    }

    private String reasonText(ObjectNode item) {
        JsonNode reasons = item.path("reasons");
        if (reasons.isArray() && !reasons.isEmpty()) {
            List<String> list = new ArrayList<>();
            reasons.forEach(r -> list.add(r.asText()));
            return String.join("；", list);
        }
        return "未通过自包含检查";
    }

    private String retryHint(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return "";
        }
        return "\n\n上一次质检输出不合格，原因如下，请重新输出完整数组：\n- " + String.join("\n- ", errors);
    }

    private String stripFence(String content) {
        String text = content == null ? "" : content.trim();
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    public record Result(List<JsonNode> accepted, List<String> rejected) {
    }
}

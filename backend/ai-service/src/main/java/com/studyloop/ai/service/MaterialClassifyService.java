package com.studyloop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studyloop.ai.client.LlmClient;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 资料类型识别：只按资料用途判断，不让标题里的零星关键词带偏。
 * 上传时没选类型就由这里返回 LECTURE / ASSIGNMENT / LAB / REVIEW / SYLLABUS / TEXTBOOK。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialClassifyService {

    private static final Set<String> SOURCE_TYPES = Set.of(
            "LECTURE", "ASSIGNMENT", "LAB", "REVIEW", "SYLLABUS", "TEXTBOOK");
    private static final int MAX_PAGES = 3;
    private static final int MAX_CHARS = 900;

    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;

    public MaterialClassifyService(LlmClient llmClient, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
    }

    public JsonNode classify(Map<String, Object> body) {
        String title = text(body == null ? null : body.get("title"));
        String fileName = text(body == null ? null : body.get("fileName"));
        String fileType = text(body == null ? null : body.get("fileType"));

        StringBuilder samples = new StringBuilder();
        Object rawPages = body == null ? null : body.get("pages");
        if (rawPages instanceof List<?> pages) {
            int count = 0;
            for (Object raw : pages) {
                if (count >= MAX_PAGES) break;
                if (!(raw instanceof Map<?, ?> page)) continue;
                String content = text(page.get("text")).replaceAll("\\s+", " ").trim();
                if (content.isEmpty()) continue;
                if (content.length() > MAX_CHARS) content = content.substring(0, MAX_CHARS);
                samples.append("---- 第").append(text(page.get("page"))).append("页 ----\n")
                        .append(content).append('\n');
                count++;
            }
        }

        String system = """
                你是课程资料管理助手。请判断这份资料在课程学习中的主要用途，只输出一个 JSON 对象，
                不要解释，不要 markdown 代码块。
                可选类型（只能六选一）：
                - LECTURE：课件、讲义、上课 PPT/PDF
                - ASSIGNMENT：作业、习题、参考答案
                - LAB：实验指导、实验报告、实训材料
                - REVIEW：复习提纲、复习资料、考前串讲
                - SYLLABUS：教学大纲、授课计划、课程进度表
                - TEXTBOOK：教材、参考书、长篇系统理论资料
                输出格式：{"sourceType":"LECTURE","confidence":0.92,"reason":"判断依据，20字以内"}
                判断规则：
                1. 根据资料的整体用途和结构判断；不能因为课件正文里顺带出现“作业”“实验”“复习”等词就误判。
                2. 标题/文件名和开头几页内容冲突时，以资料的整体用途为准。
                3. 资料用途确实不明确时，默认 LECTURE。
                """;
        String user = "标题：" + title + "\n原文件名：" + fileName + "\n文件格式：" + fileType
                + "\n开头页面内容：\n" + samples;
        try {
            String content = llmClient.chat(system, user.toString(), 300);
            JsonNode root = objectMapper.readTree(stripFence(content));
            String sourceType = root.path("sourceType").asText("").trim().toUpperCase();
            if (!SOURCE_TYPES.contains(sourceType)) {
                throw new IllegalStateException("模型返回了无效的资料类型：" + sourceType);
            }
            ObjectNode result = objectMapper.createObjectNode();
            result.put("sourceType", sourceType);
            if (root.has("confidence")) {
                result.put("confidence", root.path("confidence").asDouble(0));
            }
            if (root.has("reason")) {
                result.put("reason", root.path("reason").asText(""));
            }
            return result;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR,
                    "AI 资料分类失败：" + (e.getMessage() == null ? "未知错误" : e.getMessage()));
        }
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String stripFence(String content) {
        String value = content == null ? "" : content.trim();
        if (value.startsWith("```")) {
            int first = value.indexOf('\n');
            int last = value.lastIndexOf("```");
            if (first >= 0 && last > first) {
                value = value.substring(first + 1, last).trim();
            }
        }
        return value;
    }
}

package com.studyloop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.ai.client.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 把一章过细的知识点归并成 10-20 个可出题主题。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeConsolidateService {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeConsolidateService.class);
    private static final String CHAIN_SYSTEM = """
            你是课程教研员。输入一章的主题列表，每个主题含 id、名称、摘要和成员知识点。
            请把主题整理成“知识串”与“单点知识”，输出 JSON 数组，不要解释、不要 markdown。
            每个元素：{"kind":"CHAIN|POINT","name":"名称（不超过20字）","coreQuestion":"不超过30字","summary":"不超过40字","steps":[{"step":1,"action":"不超过8字","description":"不超过30字","topicIds":[整数],"knowledgeIds":[整数]}]}。
            输出必须精简，描述短句，避免重复复述输入。
            规则：
            1. CHAIN 必须是一条有先后顺序的解题/思维路线，至少 2 步，建议 2-6 步；每一步要写清操作或判断，以及知识点在路线中的作用。
            2. 尽量将同一流程、同一机制的主题合并成一条链；一个主题如果内部确有多个步骤，也可以拆成一条链的多个步骤。不要把互不相关的主题硬凑成链。
            3. POINT 是定义、报文格式、分类、参数、单一事实等只需一个步骤的知识，steps 只能有 1 步，仍要给出 topicIds/knowledgeIds。
            4. 每个输入 topic id 必须且只能出现在一个 CHAIN/POINT 中，不能遗漏、不能重复；knowledgeIds 只能来自该主题的成员。
            5. 数量由内容决定，不预设总数；不要为了凑数造链，也不要把真正的路线拆成多个 POINT。
            6. 只输出能直接阅读的 JSON 数组；单点事实不要硬编多步。
            """;

    private static final String GLOBAL_SYSTEM = """
            你是课程教研组长，只做全局合并判断。
            输入是带 index 的主题列表；输出 JSON 数组，不要解释，不要 markdown。
            每个元素：{"merge":[整数index,...],"name":"合并后的主题名（不超过30字）"}。
            只输出确实语义重复、上下位包含或同一流程被拆开的主题组；
            不需要合并的主题不要输出；不要为了凑数量合并；不要遗漏任何 index 到多个组。
            如果没有需要合并的，输出 []。
            """;

    private static final String REVIEW_SYSTEM = """
            你是课程教研组长，负责复核第一版知识点主题。
            输入包含原始教学点和第一版主题；输出修订后的 JSON 数组，不要解释，不要 markdown。
            每个元素：{"name":"主题名（不超过30字）","summary":"一句话概括","memberIds":[整数]}。
            复核规则：
            1. 合并语义重复、上下位包含、同一流程不同步骤的主题；
            2. 过细的实现细节（具体工具、具体驱动、具体实验）并入所属教学主题，不单独成题；
            3. 主题名必须是教学内容层面的概括，不要出现“等”“其他”“综合”；
            4. 每个原始教学点必须且只能出现一次；
            5. 复核后的数量由实际考点决定，不预设固定区间；
            6. 不要为了凑数量拆主题，也不要为了少量强行合并不同考点。
            """;

    private static final String SYSTEM = """
            你是课程教研员。把给定的细碎知识点归并成“可出题主题”，数量由你根据本章实际考点密度决定，不预设固定数量。
            只输出 JSON 数组，不要解释，不要 markdown。
            每个元素：{"name":"主题名（不超过30字）","summary":"一句话概括","memberIds":[整数]}。
            规则：
            1. 每个输入 id 必须且只能出现在一个主题里，不能遗漏、不能重复；
            2. 主题按教学逻辑合并，不要按页码简单切块；
            3. 删除课程介绍、教材、先修课、考试安排等非教学内容；
            4. 主题名要能直接作为出题范围，不要写“其他”“综合”这种空名；
            5. 简单章节可以少到几个主题，复杂章节可以多到二三十个；不要为了凑数拆主题，也不要为了简洁漏掉考点。
            """;
    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;

    public KnowledgeConsolidateService(LlmClient llmClient, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
    }

    public List<JsonNode> consolidate(Map<String, Object> body) {
        String chapter = String.valueOf(body.getOrDefault("chapter", ""));
        Object knowledge = body.getOrDefault("knowledge", List.of());
        String prompt = "章节：" + chapter + "\n知识点列表：\n" + objectMapper.valueToTree(knowledge).toString();
        String content = llmClient.chat(SYSTEM, prompt, 3000);
        try {
            JsonNode root = objectMapper.readTree(stripFence(content));
            if (!root.isArray()) return List.of();
            List<JsonNode> result = new ArrayList<>();
            root.forEach(result::add);
            return result;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 章节主题 → 知识串/单点知识。 */
    public List<JsonNode> consolidateChains(Map<String, Object> body) {
        String chapter = String.valueOf(body.getOrDefault("chapter", ""));
        Object topics = body.getOrDefault("topics", List.of());
        String prompt = "章节：" + chapter + "\n主题列表：\n" + objectMapper.valueToTree(topics).toString();
        for (int attempt = 1; attempt <= 2; attempt++) {
            String content = null;
            try {
                content = llmClient.chat(CHAIN_SYSTEM, prompt, 5000);
                JsonNode root = objectMapper.readTree(stripFence(content));
                JsonNode array = root.isArray() ? root : root.path("chains");
                if (!array.isArray()) {
                    LOG.warn("知识串 AI 非数组 attempt={} contentLen={} head={}", attempt,
                            content == null ? 0 : content.length(),
                            content == null ? "" : content.substring(0, Math.min(content.length(), 300)));
                    continue;
                }
                List<JsonNode> result = new ArrayList<>();
                array.forEach(result::add);
                LOG.info("知识串 AI ok attempt={} candidates={} contentLen={}", attempt, result.size(),
                        content.length());
                return result;
            } catch (Exception e) {
                LOG.warn("知识串 AI 调用/解析失败 attempt={} contentLen={} err={}", attempt,
                        content == null ? 0 : content.length(), e.getMessage());
            }
        }
        return List.of();
    }

    /** 全局复核：只返回合并组，输出小，避免模型长时间重写全部主题。 */
    public List<JsonNode> reviewGlobal(Map<String, Object> body) {
        String chapter = String.valueOf(body.getOrDefault("chapter", ""));
        Object topics = body.getOrDefault("topics", List.of());
        String prompt = "章节：" + chapter + "\n主题列表（index 从 0 开始）："
                + objectMapper.valueToTree(topics).toString();
        String content = llmClient.chat(GLOBAL_SYSTEM, prompt, 1500);
        try {
            JsonNode root = objectMapper.readTree(stripFence(content));
            if (!root.isArray()) return List.of();
            List<JsonNode> result = new ArrayList<>();
            root.forEach(result::add);
            return result;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 第二次 AI 复核：合并近义/过细主题，输出最终教学主题。 */
    public List<JsonNode> review(Map<String, Object> body) {
        String chapter = String.valueOf(body.getOrDefault("chapter", ""));
        Object knowledge = body.getOrDefault("knowledge", List.of());
        Object topics = body.getOrDefault("topics", List.of());
        String prompt = "章节：" + chapter
                + "\n原始教学点：" + objectMapper.valueToTree(knowledge).toString()
                + "\n第一版主题：" + objectMapper.valueToTree(topics).toString();
        String content = llmClient.chat(REVIEW_SYSTEM, prompt, 4000);
        try {
            JsonNode root = objectMapper.readTree(stripFence(content));
            if (!root.isArray()) return List.of();
            List<JsonNode> result = new ArrayList<>();
            root.forEach(result::add);
            return result;
        } catch (Exception e) {
            return List.of();
        }
    }

    private String stripFence(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("```")) {
            int first = t.indexOf('\n');
            int last = t.lastIndexOf("```");
            if (first >= 0 && last > first) t = t.substring(first + 1, last);
        }
        return t.trim();
    }
}

package com.studyloop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.ai.client.LlmClient;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 让模型根据每页页首文本判断教材章节边界。
 * 输入只传页号和页首片段，不把整本 PDF 二进制塞给模型。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class ChapterSplitServiceImpl implements ChapterSplitService {

    private static final int MAX_PAGES = 180;
    private static final int HEAD_CHARS = 280;

    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;

    public ChapterSplitServiceImpl(LlmClient llmClient, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public JsonNode split(Map<String, Object> body) {
        Object raw = body == null ? null : body.get("pages");
        if (!(raw instanceof List<?> pages) || pages.size() < 2) {
            throw new BizException(ErrorCode.PARAM_ERROR, "页数不足，无法识别章节");
        }
        StringBuilder user = new StringBuilder();
        user.append("课程/资料：").append(body.getOrDefault("courseId", ""))
                .append(" / ").append(body.getOrDefault("materialId", "")).append("\n");
        user.append("下面是按页给出的页首文本。请识别章节边界。\n\n");
        int count = 0;
        for (Object item : pages) {
            if (count++ >= MAX_PAGES) {
                break;
            }
            if (!(item instanceof Map<?, ?> page)) {
                continue;
            }
            Object no = page.get("page");
            Object text = page.get("text");
            String value = text == null ? "" : String.valueOf(text);
            value = value.replaceAll("\\s+", " ").trim();
            if (value.length() > HEAD_CHARS) {
                value = value.substring(0, HEAD_CHARS);
            }
            user.append("p").append(no).append(": ").append(value).append('\n');
        }
        String system = """
                你是课程教材结构整理器。根据每页页首文本识别章节边界。
                只输出 JSON 对象，不要解释、不要 markdown 代码块：
                {"chapters":[{"title":"第1章 操作系统概述","startPage":1,"endPage":12,"confidence":0.9}]}
                规则：
                1. 章节必须按页码升序，startPage/endPage 为整数，startPage <= endPage。
                2. 章节之间不重叠；尽量覆盖所有页。
                3. 只拆出“章/讲/专题”级别的结构，不要把每页的小标题、例子、练习或目录条目拆成章节；没有明显多个章级边界时返回 {"chapters":[]}。
                4. 不要把“目录/前言/封面/参考文献”硬凑成课程章节，除非内容确实构成一章。
                5. title 用页面里的真实标题，不要编造；宁可少拆，也不要把一份完整讲义拆成零碎多章。
                """;
        try {
            String content = llmClient.chat(system, user.toString(), 2200);
            JsonNode root = objectMapper.readTree(stripFence(content));
            if (!root.path("chapters").isArray()) {
                throw new IllegalStateException("模型没有返回 chapters 数组");
            }
            return root;
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR,
                    "AI 目录识别失败：" + (e.getMessage() == null ? "未知错误" : e.getMessage()));
        }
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

package com.studyloop.ai.service;

import com.studyloop.ai.client.LlmClient;
import org.springframework.stereotype.Service;

import java.util.Map;

/** 重写已有题目的解析，要求具体到题干和选项。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class AnalysisRewriteService {

    private static final String SYSTEM = """
            你是课程助教。只输出一段中文解析，不要 markdown，不要“解析：”前缀。
            选择题（SINGLE / MULTIPLE / JUDGE）必须逐个讲解题目给出的每一个选项：
            1. 正确选项说明为什么正确；
            2. 每一个错误选项都说明错在哪里，不能只解释一个错误项或跳过任何选项；
            3. 每个选项都要出现对应的选项字母（A、B、C、D……；判断题用“正确/错误”），并引用题干或选项中的具体表述；
            4. 多选题有多个正确项时，每一个正确项和每一个错误项都必须解释。
            非选择题直接说明参考答案的依据和关键点。
            禁止写“考查了……理解”“有助于掌握……”这类空话。解析要完整，但控制在 320 字以内。
            """;

    private final LlmClient llmClient;

    public AnalysisRewriteService(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    public String rewrite(Map<String, Object> body) {
        String stem = String.valueOf(body.getOrDefault("stem", ""));
        String options = String.valueOf(body.getOrDefault("options", "[]"));
        String answer = String.valueOf(body.getOrDefault("answer", ""));
        String type = String.valueOf(body.getOrDefault("type", ""));
        String prompt = "题型：" + type + "\n题干：" + stem + "\n选项：" + options + "\n正确答案：" + answer;
        return llmClient.chat(SYSTEM, prompt, 900).trim();
    }
}

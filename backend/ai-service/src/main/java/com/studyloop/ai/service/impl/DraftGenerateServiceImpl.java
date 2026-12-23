package com.studyloop.ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studyloop.ai.client.LlmClient;
import com.studyloop.ai.config.AiProperties;
import com.studyloop.ai.dto.DraftGenerateRequest;
import com.studyloop.ai.service.DraftGenerateService;
import com.studyloop.ai.service.DraftQualityService;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.validate.JsonSchemaValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 出题：按题型模板生成，不让模型自由发挥。
 * <p>
 * 硬约束（代码校验，不靠 prompt）：
 * 1. 输出必须过 question-draft Schema；
 * 2. 引用的 knowledge_id 必须在给定列表里；
 * 3. 小题分值之和 = 总分，评分点分值之和 = 对应小题分值；
 * 4. 综合题要有主考点、关联考点、易混点。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class DraftGenerateServiceImpl implements DraftGenerateService {

    private static final Logger LOG = LoggerFactory.getLogger(DraftGenerateServiceImpl.class);

    private static final String SYSTEM_PROMPT = """
            你是一位命题老师。你只输出 JSON 数组，不要解释，不要 markdown 代码块。
            每一道题都必须挂到给定的知识点上，不能引用列表外的知识点。
            每道题都必须让没有看过原始资料的学生仅凭题干就能作答；题干不能依赖原文、页码或课程文件。
            选择题（SINGLE/MULTIPLE/JUDGE）的 explain 必须逐个解释题目给出的每一个选项：正确选项说明为什么正确，每一个错误选项说明错在哪里，并且每个选项都要出现对应的选项字母（判断题用“正确/错误”）；多选题每个正确项和错误项都要解释，禁止遗漏任何选项或只挑部分错误项分析。
            非选择题的 explain 说明参考答案依据和关键点。禁止只写“考查了……理解”这类空话。
            """;

    private final LlmClient llmClient;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final DraftQualityService qualityService;

    public DraftGenerateServiceImpl(LlmClient llmClient, AiProperties properties, ObjectMapper objectMapper,
                                    DraftQualityService qualityService) {
        this.llmClient = llmClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.qualityService = qualityService;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<JsonNode> generate(DraftGenerateRequest request) {
        if (!properties.usable()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 未配置，无法出题");
        }
        if (request.getKnowledge() == null || request.getKnowledge().isEmpty()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "至少需要一个知识点");
        }
        if (request.getMaterialId() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "缺少来源资料，无法生成带原文依据的题目");
        }

        Set<Long> allowedIds = request.getKnowledge().stream()
                .map(DraftGenerateRequest.KnowledgeRef::getId)
                .collect(Collectors.toSet());
        String sourceContext = resolveSourceContext(request);

        List<String> errors = List.of();
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                int maxTokens = switch (request.getType()) {
                    case "SUBJECTIVE", "CODE", "COMPOSITE" -> 8000;
                    // 选择题需要 4 个选项 + 逐项解析 + 证据/子题，2400 会把 JSON 截断
                    default -> 4000;
                };
                String content = llmClient.chat(SYSTEM_PROMPT, buildPrompt(request) + retryHint(errors), maxTokens);
                JsonNode root = objectMapper.readTree(stripFence(content));
                if (!root.isArray()) {
                    errors = List.of("根节点必须是数组");
                    continue;
                }

                List<JsonNode> drafts = new ArrayList<>();
                List<String> problems = new ArrayList<>();
                for (JsonNode item : root) {
                    if (!(item instanceof ObjectNode node)) {
                        // 代码题模型有时直接返回一段代码字符串，包成一道可入库的代码题
                        if (item.isTextual() && "CODE".equals(request.getType())) {
                            drafts.add(codeFallback(item.asText(), request));
                        } else {
                            problems.add("元素不是对象");
                        }
                        continue;
                    }
                    normalize(node, request.getMaterialId());
                    List<String> itemErrors = validateDraft(node, allowedIds, request.getType(), request.getEvidence(), sourceContext);
                    if (itemErrors.isEmpty()) {
                        drafts.add(node);
                    } else {
                        problems.add("第 " + (drafts.size() + 1) + " 题: " + String.join("; ", itemErrors));
                    }
                }

                if (problems.isEmpty()) {
                    if (drafts.isEmpty()) {
                        errors = List.of("模型没有返回可用题目");
                        continue;
                    }
                    DraftQualityService.Result quality = qualityService.review(drafts);
                    if (!quality.accepted().isEmpty()) {
                        if (!quality.rejected().isEmpty()) {
                            LOG.warn("出题第 {} 次部分题目质检未通过，保留 {} 条", attempt, quality.accepted().size());
                        }
                        return quality.accepted();
                    }
                    errors = quality.rejected().isEmpty()
                            ? List.of("题目质检未通过")
                            : quality.rejected();
                    LOG.warn("出题第 {} 次质检未通过 {} 条", attempt, errors.size());
                    continue;
                }
                errors = problems;
                LOG.warn("出题第 {} 次有 {} 题不合格", attempt, problems.size());
            } catch (Exception e) {
                String message = e.getMessage() == null ? "未知错误" : e.getMessage();
                String fatal = nonRetryableAiMessage(message);
                if (fatal != null) {
                    LOG.warn("出题失败且不应重试: {}", message);
                    throw new BizException(ErrorCode.SYSTEM_ERROR, fatal);
                }
                errors = List.of(message);
                LOG.warn("出题第 {} 次失败: {}", attempt, errors);
            }
        }
        throw new BizException(ErrorCode.SYSTEM_ERROR, "出题失败：" + String.join("; ", errors));
    }

    /**
     * 额度耗尽、鉴权失败、模型不存在等错误重试多少次都不会好，
     * 直接返回能指导学生处理的原因，别再把这类失败当成格式问题重跑。
     */
    private String nonRetryableAiMessage(String message) {
        String lower = message == null ? "" : message.toLowerCase();
        if (lower.contains("429") || lower.contains("too many requests") || lower.contains("usage limit")
                || lower.contains("quota") || lower.contains("insufficient balance") || lower.contains("402")) {
            return "AI 额度不足，请恢复额度、切换模型或更换 API Key 后重试";
        }
        if (lower.contains("401") || lower.contains("unauthorized") || lower.contains("invalid api key")
                || lower.contains("api key")) {
            return "AI 鉴权失败，请检查 AI 设置里的 API Key";
        }
        if (lower.contains("model not found") || lower.contains("model_not_found")
                || (lower.contains("does not exist") && lower.contains("model"))) {
            return "AI 模型不存在，请检查 AI 设置里的模型名";
        }
        return null;
    }

    /**
     * 归一化模型的小毛病，而不是让前端去兼容：
     * - 选项自带「A. 」前缀，去掉，否则前端会显示成「A. A. …」；
     * - 证据里的 material_id 由服务端覆盖，防止模型编造。
     */
    private void normalize(ObjectNode node, Long materialId) {
        String nodeType = node.path("type").asText();
        boolean choice = "SINGLE".equals(nodeType) || "MULTIPLE".equals(nodeType) || "JUDGE".equals(nodeType);
        if (!choice) {
            node.remove("options");
            // 非选择题模型偶尔把参考答案输出成字符串，统一成数组
            if (node.path("answer").isTextual()) {
                String answer = node.path("answer").asText();
                node.putArray("answer").add(answer);
            }
        }
        JsonNode options = node.path("options");
        if (options instanceof com.fasterxml.jackson.databind.node.ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                JsonNode option = array.get(i);
                if (option.isTextual()) {
                    String text = option.asText().replaceFirst("^[A-Ha-h][.、)]\\s*", "");
                    array.set(i, objectMapper.getNodeFactory().textNode(text));
                }
            }
        }

        if (materialId != null) {
            for (JsonNode evidence : node.path("evidence")) {
                if (evidence instanceof ObjectNode ev) {
                    ev.put("material_id", materialId);
                }
            }
        }
    }

    /** 结构校验之外，再查业务规则 */
    private List<String> validateDraft(ObjectNode node, Set<Long> allowedIds, String expectedType,
                                       List<DraftGenerateRequest.EvidenceRef> provided, String sourceContext) {
        List<String> errors = new ArrayList<>(JsonSchemaValidator.validate("question-draft", node));

        if (!expectedType.equals(node.path("type").asText())) {
            errors.add("题型应为 " + expectedType);
        }
        boolean choice = "SINGLE".equals(expectedType) || "MULTIPLE".equals(expectedType) || "JUDGE".equals(expectedType);
        if (!choice && node.path("options").isArray() && !node.path("options").isEmpty()) {
            errors.add(expectedType + " 不应带 options");
        }
        if ("BLANK".equals(expectedType) && !node.path("stem").asText("").contains("__")) {
            errors.add("填空题题干必须包含下划线空位");
        }

        // 题干必须自包含：不允许把学生送回原文/页码/课件
        if (sourceContext == null || sourceContext.isBlank()) {
            errors.add("缺少完整原文上下文，不能生成可作答的题");
        } else if (sourceContext.strip().length() < 40) {
            errors.add("原文只有标题/过短，不足以生成有依据的题");
        } else if (sourceContext.contains("\uFFFD")) {
            errors.add("原文含乱码，先修复解析文本再出题");
        }
        String stem = node.path("stem").asText("");
        if (stem.contains("\uFFFD")) {
            errors.add("题干含乱码，拒绝入库");
        }
        for (JsonNode option : node.path("options")) {
            if (option.isTextual() && option.asText().contains("\uFFFD")) {
                errors.add("选项含乱码，拒绝入库");
                break;
            }
        }
        if (choice) {
            String explanation = node.path("explain").asText("");
            List<String> missing = missingOptionMentions(explanation, node.path("options"));
            if (!missing.isEmpty()) {
                errors.add("解析必须逐个讲解所有选项，缺少：" + String.join("、", missing));
            }
        }
        if (stem.length() < 8) {
            errors.add("题干过短，无法提供作答条件");
        }
        if (java.util.regex.Pattern.compile("(原文|课件|资料第|第\\s*\\d+\\s*页|如图所示|上述材料|根据知识点|本页|上一页)")
                .matcher(stem).find()) {
            errors.add("题干引用了外部原文/页码，必须把条件写进题干");
        }

        // 证据必须来自调用方给的原文，不允许模型自己编
        if (provided == null || provided.isEmpty()) {
            errors.add("没有提供证据来源，不能出题");
        } else {
            for (JsonNode evidence : node.path("evidence")) {
                int page = evidence.path("page").asInt();
                String quote = evidence.path("quote").asText("");
                // 证据可以引用整页原文中的任意一句，不必和调用方给的示例 quote 完全同一句；
                // 但必须能在完整 sourceContext 找到，不能是模型编造的。
                boolean inSource = sourceContext != null && !sourceContext.isBlank()
                        && quoteMatch(sourceContext, quote);
                boolean matched = inSource || provided.stream().anyMatch(p ->
                        p.getPage() != null && p.getPage() == page
                                && p.getQuote() != null && quoteMatch(p.getQuote(), quote));
                if (!matched) {
                    errors.add("证据与原文不符：第 " + page + " 页「" + quote + "」");
                }
            }
        }

        Set<Long> used = new HashSet<>();
        for (JsonNode k : node.path("knowledge")) {
            long id = k.path("knowledge_id").asLong();
            if (!allowedIds.contains(id)) {
                errors.add("引用了给定列表外的知识点 " + id);
            }
            used.add(id);
        }

        double total = node.path("total_score").asDouble();
        JsonNode subs = node.path("sub_questions");
        if (subs.isArray() && !subs.isEmpty()) {
            double sum = 0;
            for (JsonNode sub : subs) {
                sum += sub.path("score").asDouble();
                double rubricSum = 0;
                for (JsonNode point : sub.path("rubric")) {
                    rubricSum += point.path("score").asDouble();
                }
                if (Math.abs(rubricSum - sub.path("score").asDouble()) > 0.01) {
                    errors.add("小题 " + sub.path("no").asInt() + " 的评分点分值之和与小题分不符");
                }
            }
            if (Math.abs(sum - total) > 0.01) {
                errors.add("小问分值之和与总分不符");
            }
        }

        if ("COMPOSITE".equals(expectedType) && used.size() < 5) {
            errors.add("综合题至少要挂 5 个知识点，当前 " + used.size());
        }
        return errors;
    }

    /** 选择题解析必须逐个覆盖每个选项：出现选项字母，或引用该选项文本。 */
    private List<String> missingOptionMentions(String analysis, JsonNode options) {
        List<String> missing = new ArrayList<>();
        String text = analysis == null ? "" : analysis;
        for (int i = 0; i < options.size(); i++) {
            String letter = String.valueOf((char) ('A' + i));
            boolean letterHit = java.util.regex.Pattern.compile("(?<![A-Za-z])" + letter + "(?![A-Za-z])")
                    .matcher(text).find();
            String option = options.get(i).asText("").trim();
            boolean textHit = option.length() >= 2 && text.contains(option);
            if (!letterHit && !textHit) {
                missing.add(letter + "（" + (option.length() > 12 ? option.substring(0, 12) + "…" : option) + "）");
            }
        }
        return missing;
    }

    /** 证据片段允许有省略和标点差异，用去空白后的包含关系判断 */
    private boolean quoteMatch(String source, String quote) {
        String a = source.replaceAll("\\s+", "");
        String b = quote.replaceAll("\\s+", "");
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.contains(b) || b.contains(a);
    }

    private String buildPrompt(DraftGenerateRequest request) {
        String kps = request.getKnowledge().stream()
                .map(k -> "- id=" + k.getId() + "：" + k.getName())
                .collect(Collectors.joining("\n"));

        String evidence = "";
        if (request.getEvidence() != null && !request.getEvidence().isEmpty()) {
            evidence = request.getEvidence().stream()
                    .map(e -> "- 知识点 " + e.getKnowledgeId() + "：第 " + e.getPage() + " 页「"
                            + (e.getQuote() == null ? "" : e.getQuote()) + "」信号 " + e.getSignal())
                    .collect(Collectors.joining("\n", "原文证据：\n", "\n"));
        }

        String source = request.getSourceContext();
        if ((source == null || source.isBlank()) && request.getEvidence() != null) {
            source = request.getEvidence().stream()
                    .map(DraftGenerateRequest.EvidenceRef::getPageText)
                    .filter(v -> v != null && !v.isBlank())
                    .collect(Collectors.joining("\n\n"));
        }
        if (source == null) {
            source = "";
        }

        String typeRule = switch (request.getType()) {
            case "SINGLE" -> "单选题：4 个选项，answer 1 个字母；options 必填。";
            case "MULTIPLE" -> "多选题：4 个选项，answer 2~3 个字母；options 必填。";
            case "JUDGE" -> "判断题：options 固定 [\"正确\",\"错误\"]，answer 只填 [\"A\"] 或 [\"B\"]。";
            case "BLANK" -> "填空题：题干用 ____ 留空，不要 options；answer 给 1~3 个可接受答案。";
            case "SUBJECTIVE" -> "主观题（简答/论述）：不要 options；answer 写参考答案，题干要求分点作答。";
            case "COMPOSITE" -> "综合题：不要 options；必须给 sub_questions，小问分值合计等于 total_score。";
            case "CODE" -> "代码题：不要 options；题干给编程要求与输入输出，answer 写参考代码，explain 写评分点。";
            default -> "按题型 " + request.getType() + " 的标准格式输出。";
        };

        return """
                请基于下面的完整课程资料出 %d 道题，题型为 %s。
                题型要求：%s
                目标认知层级：%s；同一批题尽量不要集中在同一层。
                每道题输出一个对象，全部放在一个 JSON 数组里，结构：
                {
                  "type": "%s",
                  "stem": "题干",
                  "options": ["选项A","选项B"],
                  "answer": ["A"],
                  "total_score": 2,
                  "difficulty": 1~5,
                  "bloom": "REMEMBER|UNDERSTAND|APPLY|ANALYZE",
                  "source": "AI",
                  "knowledge": [{"knowledge_id": 数字, "weight": 0~1, "role": "PRIMARY|RELATED|CONFUSABLE"}],
                  "sub_questions": [{"no":1,"stem":"...","score":8,"answer":"...","rubric":[{"point":"...","score":4,"knowledge_id":数字}]}],
                  "evidence": [{"material_id": 1, "page": 1, "quote": "原文片段"}],
                  "explain": "选择题：逐个选项说明正误原因（A/B/C/D 每个字母都必须出现，判断题写正确/错误）；非选择题：参考答案依据和关键点"
                }

                硬性规则：
                - 题干必须自包含：作答所需的背景、定义、条件、数据、案例全部写进题干；
                - 禁止出现「原文、课件、资料第X页、第X页、如图所示、上述材料、根据知识点、本页、上一页」等外部指代；
                - 如果题目使用案例，必须把案例事实写进题干，不能只写「某项目」；
                - 原文不足以支撑一道可作答的题时，返回空数组 []，不要编造；
                - 只能使用下面列出的 knowledge_id；
                - 单选/判断 1 个知识点，多选 2~3 个，综合题 5~8 个（1 主考点 + 若干关联 + 1 易混）；
                - 综合题必须有小问 sub_questions，小问分值之和等于 total_score，每个小题的评分点分值之和等于该小题分值；
                - 非综合题需要评分点时可以给顶层 rubric 数组（每项 point/score/knowledge_id）；综合题的评分点必须放在对应 sub_questions.rubric 内；不要输出契约之外的字段；
                - evidence 至少一条，页码和原文要来自下面的完整原文；
                - 题干用中文；选择题提供 4 个选项，其他题型不要 options。

                可用知识点：
                %s
                %s

                本节完整原文（出题依据，不要把「原文」二字写进题干）：
                %s
                """.formatted(request.getCount(), request.getType(), typeRule,
                        request.getBloomTarget() == null || request.getBloomTarget().isBlank()
                                ? "REMEMBER,UNDERSTAND,APPLY" : request.getBloomTarget(),
                        request.getType(), kps, evidence, source);
    }

    private String resolveSourceContext(DraftGenerateRequest request) {
        if (request.getSourceContext() != null && !request.getSourceContext().isBlank()) {
            return request.getSourceContext();
        }
        if (request.getEvidence() == null) {
            return "";
        }
        return request.getEvidence().stream()
                .map(DraftGenerateRequest.EvidenceRef::getPageText)
                .filter(v -> v != null && !v.isBlank())
                .collect(Collectors.joining("\n\n"));
    }

    private String retryHint(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return "";
        }
        return "\n\n上一次输出有不合格项，请修正后重新输出完整数组：\n- " + String.join("\n- ", errors);
    }

    private ObjectNode codeFallback(String code, DraftGenerateRequest request) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("type", "CODE");
        node.put("stem", "请根据知识点编写代码，并说明关键步骤与运行结果。");
        node.put("total_score", 10);
        node.put("difficulty", 3);
        node.put("bloom", "APPLY");
        node.put("source", "AI");
        node.put("explain", "按参考实现、边界处理和关键步骤评分");
        node.putArray("answer").add(code.trim());
        var knowledge = node.putArray("knowledge").addObject();
        knowledge.put("knowledge_id", request.getKnowledge().get(0).getId());
        knowledge.put("weight", 1);
        knowledge.put("role", "PRIMARY");
        var evidence = node.putArray("evidence").addObject();
        if (request.getEvidence() != null && !request.getEvidence().isEmpty()) {
            var first = request.getEvidence().get(0);
            evidence.put("material_id", request.getMaterialId() == null ? 1 : request.getMaterialId());
            evidence.put("page", first.getPage() == null ? 1 : first.getPage());
            evidence.put("quote", first.getQuote() == null ? "代码题" : first.getQuote());
        } else {
            evidence.put("material_id", request.getMaterialId() == null ? 1 : request.getMaterialId());
            evidence.put("page", 1);
            evidence.put("quote", "代码题");
        }
        node.putArray("sub_questions");
        return node;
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
}

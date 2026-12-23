package com.studyloop.ai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.ai.dto.GradeRequest;
import com.studyloop.ai.dto.PageParseRequest;
import com.studyloop.ai.service.AiService;
import com.studyloop.ai.service.DraftGenerateService;
import com.studyloop.ai.service.ExamExtractService;
import com.studyloop.ai.service.KnowledgeExtractService;
import com.studyloop.ai.service.ChapterSplitService;
import com.studyloop.ai.service.MaterialClassifyService;
import com.studyloop.ai.service.PageParseService;
import com.studyloop.ai.service.AnalysisRewriteService;
import com.studyloop.ai.service.KnowledgeConsolidateService;
import com.studyloop.ai.service.impl.AssessmentExtractServiceImpl;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * AI 内部能力：只供 content/practice 通过内部 token 调用。
 * <p>
 * 这些接口不在网关路由里，避免登录用户绕过业务校验直接消耗模型额度。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "教育 AI（内部）")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/internal/ai")
public class InternalAiController {

    private final AiService aiService;
    private final PageParseService pageParseService;
    private final ChapterSplitService chapterSplitService;
    private final MaterialClassifyService materialClassifyService;
    private final KnowledgeExtractService knowledgeExtractService;
    private final DraftGenerateService draftGenerateService;
    private final ExamExtractService examExtractService;
    private final AssessmentExtractServiceImpl assessmentExtractService;
    private final AnalysisRewriteService analysisRewriteService;
    private final KnowledgeConsolidateService knowledgeConsolidateService;

    public InternalAiController(AiService aiService, PageParseService pageParseService,
                                        ChapterSplitService chapterSplitService,
                                MaterialClassifyService materialClassifyService,
                                KnowledgeExtractService knowledgeExtractService,
                                DraftGenerateService draftGenerateService,
                                ExamExtractService examExtractService,
                                AssessmentExtractServiceImpl assessmentExtractService,
                                AnalysisRewriteService analysisRewriteService,
                                KnowledgeConsolidateService knowledgeConsolidateService) {
        this.aiService = aiService;
        this.pageParseService = pageParseService;
        this.chapterSplitService = chapterSplitService;
        this.materialClassifyService = materialClassifyService;
        this.knowledgeExtractService = knowledgeExtractService;
        this.draftGenerateService = draftGenerateService;
        this.examExtractService = examExtractService;
        this.assessmentExtractService = assessmentExtractService;
        this.analysisRewriteService = analysisRewriteService;
        this.knowledgeConsolidateService = knowledgeConsolidateService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "识别教材页面的章节边界")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/extract-chapters")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<JsonNode> extractChapters(@RequestBody Map<String, Object> body) {
        return Result.ok(chapterSplitService.split(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "自动识别未指定分类的资料类型")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/classify-material")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<JsonNode> classifyMaterial(@RequestBody Map<String, Object> body) {
        return Result.ok(materialClassifyService.classify(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "页面解析：一段原文 → 结构化页面")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/parse-page")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<JsonNode> parsePage(@RequestBody @Valid PageParseRequest request) {
        return Result.ok(pageParseService.parse(request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "知识点抽取：几页原文 → 带证据的知识点候选")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/extract-knowledge")
    public Result<List<JsonNode>> extractKnowledge(
            // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
            // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
            @RequestBody @Valid com.studyloop.ai.dto.KnowledgeExtractRequest request) {
        return Result.ok(knowledgeExtractService.extract(request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "从试卷页面抽取真题")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/extract-exam-items")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> extractExamItems(@RequestBody Map<String, Object> body) {
        return Result.ok(examExtractService.extract(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "从课件抽取考核方案（期末占比/成绩组成/题型分值）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/extract-assessment")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<JsonNode> extractAssessment(@RequestBody Map<String, Object> body) {
        return Result.ok(assessmentExtractService.extract(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "按知识点生成题目草稿（严格 Schema + 业务校验）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/generate-drafts")
    public Result<List<JsonNode>> generateDrafts(
            // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
            // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
            @RequestBody @Valid com.studyloop.ai.dto.DraftGenerateRequest request) {
        return Result.ok(draftGenerateService.generate(request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "归并章节知识点为10-20个主题")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/consolidate-knowledge")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> consolidateKnowledge(@RequestBody Map<String, Object> body) {
        return Result.ok(knowledgeConsolidateService.consolidate(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "章节主题归并为知识串/单点知识")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/consolidate-knowledge-chains")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> consolidateKnowledgeChains(@RequestBody Map<String, Object> body) {
        return Result.ok(knowledgeConsolidateService.consolidateChains(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "AI复核并改写知识点主题")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/review-knowledge-topics")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> reviewKnowledgeTopics(@RequestBody Map<String, Object> body) {
        return Result.ok(knowledgeConsolidateService.review(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "全局复核主题合并组")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/review-knowledge-topics-global")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> reviewKnowledgeTopicsGlobal(@RequestBody Map<String, Object> body) {
        return Result.ok(knowledgeConsolidateService.reviewGlobal(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "重写已有题目的解析")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/rewrite-analysis")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<String> rewriteAnalysis(@RequestBody Map<String, Object> body) {
        return Result.ok(analysisRewriteService.rewrite(body));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "主观题按要点判分")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/grade")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<Map<String, Object>> grade(@RequestBody @Valid GradeRequest request) {
        return Result.ok(aiService.gradeSubjective(UserContext.requireUserId(), request));
    }
}

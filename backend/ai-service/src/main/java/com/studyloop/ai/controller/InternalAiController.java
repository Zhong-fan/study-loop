package com.studyloop.ai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.ai.dto.GradeRequest;
import com.studyloop.ai.dto.PageParseRequest;
import com.studyloop.ai.service.AiService;
import com.studyloop.ai.service.DraftGenerateService;
import com.studyloop.ai.service.ExamExtractService;
import com.studyloop.ai.service.KnowledgeExtractService;
import com.studyloop.ai.service.PageParseService;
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
@Tag(name = "教育 AI（内部）")
@RestController
@RequestMapping("/api/internal/ai")
public class InternalAiController {

    private final AiService aiService;
    private final PageParseService pageParseService;
    private final KnowledgeExtractService knowledgeExtractService;
    private final DraftGenerateService draftGenerateService;
    private final ExamExtractService examExtractService;
    private final AssessmentExtractServiceImpl assessmentExtractService;

    public InternalAiController(AiService aiService, PageParseService pageParseService,
                                KnowledgeExtractService knowledgeExtractService,
                                DraftGenerateService draftGenerateService,
                                ExamExtractService examExtractService,
                                AssessmentExtractServiceImpl assessmentExtractService) {
        this.aiService = aiService;
        this.pageParseService = pageParseService;
        this.knowledgeExtractService = knowledgeExtractService;
        this.draftGenerateService = draftGenerateService;
        this.examExtractService = examExtractService;
        this.assessmentExtractService = assessmentExtractService;
    }

    @Operation(summary = "页面解析：一段原文 → 结构化页面")
    @PostMapping("/parse-page")
    public Result<JsonNode> parsePage(@RequestBody @Valid PageParseRequest request) {
        return Result.ok(pageParseService.parse(request));
    }

    @Operation(summary = "知识点抽取：几页原文 → 带证据的知识点候选")
    @PostMapping("/extract-knowledge")
    public Result<List<JsonNode>> extractKnowledge(
            @RequestBody @Valid com.studyloop.ai.dto.KnowledgeExtractRequest request) {
        return Result.ok(knowledgeExtractService.extract(request));
    }

    @Operation(summary = "从试卷页面抽取真题")
    @PostMapping("/extract-exam-items")
    public Result<List<JsonNode>> extractExamItems(@RequestBody Map<String, Object> body) {
        return Result.ok(examExtractService.extract(body));
    }

    @Operation(summary = "从课件抽取考核方案（期末占比/成绩组成/题型分值）")
    @PostMapping("/extract-assessment")
    public Result<JsonNode> extractAssessment(@RequestBody Map<String, Object> body) {
        return Result.ok(assessmentExtractService.extract(body));
    }

    @Operation(summary = "按知识点生成题目草稿（严格 Schema + 业务校验）")
    @PostMapping("/generate-drafts")
    public Result<List<JsonNode>> generateDrafts(
            @RequestBody @Valid com.studyloop.ai.dto.DraftGenerateRequest request) {
        return Result.ok(draftGenerateService.generate(request));
    }

    @Operation(summary = "主观题按要点判分")
    @PostMapping("/grade")
    public Result<Map<String, Object>> grade(@RequestBody @Valid GradeRequest request) {
        return Result.ok(aiService.gradeSubjective(UserContext.requireUserId(), request));
    }
}

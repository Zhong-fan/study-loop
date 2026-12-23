package com.studyloop.practice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.PageResult;
import com.studyloop.common.result.Result;
import com.studyloop.common.web.PageGuard;
import com.studyloop.contract.KnowledgeSummary;
import com.studyloop.practice.client.AiDraftClient;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.dto.QuestionCreateRequest;
import com.studyloop.practice.dto.QuestionDraftRequest;
import com.studyloop.practice.dto.QuestionUpdateRequest;
import com.studyloop.practice.service.QuestionDraftService;
import com.studyloop.practice.service.CourseGeneratePlanService;
import com.studyloop.practice.job.QuestionCoverageJob;
import com.studyloop.practice.service.QuestionGenerateService;
import com.studyloop.practice.service.QuestionGenerateTaskService;
import com.studyloop.practice.service.QuestionExcelService;
import com.studyloop.practice.service.QuestionService;
import com.studyloop.practice.vo.ImportResultVO;
import com.studyloop.practice.vo.QuestionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 题目接口。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "题目")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;
    private final QuestionDraftService draftService;
    private final QuestionExcelService excelService;
    private final QuestionGenerateService generateService;
    private final QuestionGenerateTaskService generateTaskService;
    private final CourseGeneratePlanService planService;
    private final ContentKnowledgeClient knowledgeClient;
    private final AiDraftClient aiDraftClient;
    private final QuestionCoverageJob coverageJob;
    private final com.studyloop.practice.service.ChainCoverageService chainCoverageService;

    public QuestionController(QuestionService questionService, QuestionDraftService draftService,
                              QuestionExcelService excelService, QuestionGenerateService generateService,
                              QuestionGenerateTaskService generateTaskService,
                              CourseGeneratePlanService planService,
                              ContentKnowledgeClient knowledgeClient, AiDraftClient aiDraftClient,
                              QuestionCoverageJob coverageJob,
                              com.studyloop.practice.service.ChainCoverageService chainCoverageService) {
        this.questionService = questionService;
        this.draftService = draftService;
        this.excelService = excelService;
        this.generateService = generateService;
        this.generateTaskService = generateTaskService;
        this.planService = planService;
        this.knowledgeClient = knowledgeClient;
        this.aiDraftClient = aiDraftClient;
        this.coverageJob = coverageJob;
        this.chainCoverageService = chainCoverageService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "课程知识串题目覆盖")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/chain-coverage")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<Map<String, Object>>> chainCoverage(@RequestParam Long courseId) {
        return Result.ok(chainCoverageService.coverage(UserContext.requireContentOwnerId(), courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "立即执行题量覆盖率巡检")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/coverage/run")
    public Result<Void> runCoverage() {
        com.studyloop.common.context.UserContext.requireAdmin();
        coverageJob.run();
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "按知识点批量生成题目（核心 3 题，普通 2 题，单次最多 3 个知识点）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/generate")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<java.util.Map<String, Object>> generate(@RequestParam Long courseId,
                                                          // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                                          @RequestParam(defaultValue = "2") int limit,
                                                          // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                                          @RequestParam(required = false) Long chapterId) {
        return Result.ok(generateService.generate(UserContext.requireContentOwnerId(), courseId, limit, chapterId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "异步生成题目，立即返回任务 id")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/generate-async")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Long> generateAsync(@RequestParam Long courseId,
                                      // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                      @RequestParam(defaultValue = "2") int limit,
                                      // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                      @RequestParam(required = false) Long chapterId) {
        return Result.ok(generateTaskService.start(
                UserContext.requireContentOwnerId(), courseId, chapterId, limit));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "查询异步生成任务")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/generate-tasks/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<java.util.Map<String, Object>> generateTask(@PathVariable Long id) {
        return Result.ok(generateTaskService.get(UserContext.requireContentOwnerId(), id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "确保整门课有准备计划；自动补新章节")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/plans/ensure")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Long> ensurePlan(@RequestParam Long courseId) {
        return Result.ok(planService.ensurePlan(UserContext.requireContentOwnerId(), courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "最近一次课程准备计划")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/plans/latest")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<java.util.Map<String, Object>> latestPlan(@RequestParam Long courseId) {
        return Result.ok(planService.latest(UserContext.requireContentOwnerId(), courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "课程准备计划详情")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/plans/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<java.util.Map<String, Object>> plan(@PathVariable Long id) {
        return Result.ok(planService.view(UserContext.requireContentOwnerId(), id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "继续未完成/失败的章节")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/plans/{id}/resume")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Long> resumePlan(@PathVariable Long id) {
        return Result.ok(planService.resume(UserContext.requireContentOwnerId(), id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "AI 生成题目草稿（practice 代理，先校验课程/知识点归属）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/generate-drafts")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<List<JsonNode>> generateDrafts(@RequestBody Map<String, Object> body) {
        Long userId = UserContext.requireContentOwnerId();
        Object rawCourseId = body.get("courseId");
        if (!(rawCourseId instanceof Number number)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "缺少 courseId");
        }
        Long courseId = number.longValue();
        List<KnowledgeSummary> owned = knowledgeClient.byCourse(userId, courseId).getData();
        if (owned == null || owned.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在或没有知识点");
        }
        Set<Long> ownedIds = new HashSet<>();
        Map<Long, KnowledgeSummary> ownedById = new HashMap<>();
        for (KnowledgeSummary item : owned) {
            ownedIds.add(item.id());
            ownedById.put(item.id(), item);
        }

        Object rawKnowledge = body.get("knowledge");
        if (!(rawKnowledge instanceof List<?> list) || list.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "至少选择一个知识点");
        }
        Set<Long> selectedIds = new HashSet<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map) || !(map.get("id") instanceof Number id)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "知识点参数不正确");
            }
            if (!ownedIds.contains(id.longValue())) {
                throw new BizException(ErrorCode.NOT_FOUND, "知识点不属于该课程");
            }
            selectedIds.add(id.longValue());
        }

        // 来源资料必须属于所选知识点；前端漏传或传错时由服务端回填，禁止把证据写成 1。
        Long materialId = null;
        Object rawMaterialId = body.get("materialId");
        if (rawMaterialId instanceof Number materialNumber) {
            Long requested = materialNumber.longValue();
            boolean belongsToSelected = selectedIds.stream()
                    .map(ownedById::get)
                    .filter(Objects::nonNull)
                    .anyMatch(k -> requested.equals(k.materialId()));
            if (belongsToSelected) {
                materialId = requested;
            }
        }
        if (materialId == null) {
            materialId = selectedIds.stream()
                    .map(ownedById::get)
                    .filter(Objects::nonNull)
                    .map(KnowledgeSummary::materialId)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }
        if (materialId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "所选知识点缺少来源资料，无法生成带依据的题目");
        }

        Map<String, Object> aiBody = new LinkedHashMap<>(body);
        aiBody.remove("courseId");
        aiBody.put("materialId", materialId);
        Result<List<JsonNode>> aiResult = aiDraftClient.generateDrafts(userId, aiBody);
        if (aiResult == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 出题服务没有返回结果");
        }
        if (aiResult.getCode() != 0) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    aiResult.getMessage() == null ? "AI 出题失败" : aiResult.getMessage());
        }
        return Result.ok(aiResult.getData());
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "把 AI 草稿存入题库（含知识点关联与评分点）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/from-drafts")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<java.util.List<Long>> saveDrafts(@RequestParam Long courseId,
                                                   // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                                   @RequestParam(required = false) Long chapterId,
                                                   // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
                                                   @RequestBody java.util.List<QuestionDraftRequest> drafts) {
        return Result.ok(draftService.save(UserContext.requireContentOwnerId(), courseId, chapterId, drafts));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "Excel 导入题目（默认整批失败回滚，skipInvalid=true 时跳过错误行）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/import/excel")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<ImportResultVO> importExcel(@RequestParam("file") MultipartFile file,
                                              // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                              @RequestParam Long courseId,
                                              // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                              @RequestParam(required = false) Long chapterId,
                                              // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                              @RequestParam(defaultValue = "false") boolean skipInvalid) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要导入的文件");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith(".xlsx") && !name.endsWith(".xls")) {
            throw new IllegalArgumentException("仅支持 .xlsx / .xls 文件");
        }
        try {
            return Result.ok(excelService.importExcel(file.getInputStream(), courseId, chapterId, skipInvalid));
        } catch (IOException e) {
            throw new IllegalArgumentException("读取文件失败：" + e.getMessage());
        }
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "下载题目导入模板")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/template/excel")
    public void downloadTemplate(HttpServletResponse response) throws IOException {
        prepareExcelResponse(response, "question-import-template.xlsx");
        excelService.writeTemplate(response.getOutputStream());
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "导出题目（按当前筛选条件，最多 5000 条）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/export")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public void export(@RequestParam(required = false) Long courseId,
                       // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                       @RequestParam(required = false) String type,
                       // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                       @RequestParam(required = false) Integer status,
                       HttpServletResponse response) throws IOException {
        prepareExcelResponse(response, "questions.xlsx");
        excelService.exportExcel(courseId, type, status, response.getOutputStream());
    }

    private void prepareExcelResponse(HttpServletResponse response, String filename) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(filename, StandardCharsets.UTF_8));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "分页查询题目")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping
    public Result<PageResult<QuestionVO>> page(
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(defaultValue = "1") long page,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(defaultValue = "10") long size,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long courseId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) String type,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Integer status,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) String reviewStatus,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long knowledgeId) {
        PageGuard.check(page, size);
        return Result.ok(questionService.page(page, size, courseId, type, status, reviewStatus, knowledgeId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "错题本（最后一次作答未满分的题）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/wrong-book")
    public Result<java.util.List<QuestionVO>> wrongBook(
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long courseId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long chapterId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false)
            // [注解] @org.springframework.format.annotation.DateTimeFormat：这里以全限定名使用 @org.springframework.format.annotation.DateTimeFormat，作用与 @DateTimeFormat 相同：Spring MVC 日期参数格式化：按 ISO 日期格式把 query 参数绑定为日期类型；它只影响入站参数解析，不改变 JSON 反序列化或数据库映射。
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate date,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long knowledgeId) {
        return Result.ok(questionService.wrongBook(courseId, chapterId, date, knowledgeId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "错题本分页")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/wrong-book/page")
    public Result<PageResult<QuestionVO>> wrongBookPage(
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(defaultValue = "1") long page,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(defaultValue = "12") long size,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long courseId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long chapterId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false)
            // [注解] @org.springframework.format.annotation.DateTimeFormat：这里以全限定名使用 @org.springframework.format.annotation.DateTimeFormat，作用与 @DateTimeFormat 相同：Spring MVC 日期参数格式化：按 ISO 日期格式把 query 参数绑定为日期类型；它只影响入站参数解析，不改变 JSON 反序列化或数据库映射。
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate date,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) Long knowledgeId,
            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
            @RequestParam(required = false) String type) {
        PageGuard.check(page, size);
        return Result.ok(questionService.wrongBookPage(page, size, courseId, chapterId, date, knowledgeId, type));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "导出错题（按当前筛选条件）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/wrong-book/export")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public void exportWrongBook(@RequestParam(required = false) Long courseId,
                                // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                @RequestParam(required = false) Long chapterId,
                                // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                @RequestParam(required = false)
                                // [注解] @org.springframework.format.annotation.DateTimeFormat：这里以全限定名使用 @org.springframework.format.annotation.DateTimeFormat，作用与 @DateTimeFormat 相同：Spring MVC 日期参数格式化：按 ISO 日期格式把 query 参数绑定为日期类型；它只影响入站参数解析，不改变 JSON 反序列化或数据库映射。
                                @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                                java.time.LocalDate date,
                                HttpServletResponse response) throws IOException {
        prepareExcelResponse(response, "wrong-questions.xlsx");
        excelService.exportWrongBook(courseId, chapterId, date, response.getOutputStream());
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "题目详情（含答案与解析）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<QuestionVO> detail(@PathVariable Long id) {
        return Result.ok(questionService.get(id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "新建题目（自动生成复习卡）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<Long> create(@RequestBody @Valid QuestionCreateRequest request) {
        return Result.ok(questionService.create(request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "修改题目")
    // [注解] @PutMapping：HTTP PUT 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于更新，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PutMapping("/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<Void> update(@PathVariable Long id, @RequestBody @Valid QuestionUpdateRequest request) {
        questionService.update(id, request);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "审核题目（ACCEPTED / REJECTED / PENDING）")
    // [注解] @PutMapping：HTTP PUT 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于更新，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PutMapping("/{id}/review")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Void> review(@PathVariable Long id, @RequestParam String status) {
        questionService.review(id, status);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "删除题目")
    // [注解] @DeleteMapping：HTTP DELETE 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于删除，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @DeleteMapping("/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Void> delete(@PathVariable Long id) {
        questionService.delete(id);
        return Result.ok();
    }
}

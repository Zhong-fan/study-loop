package com.studyloop.ai.controller;

import com.studyloop.ai.config.AiConfigService;
import com.studyloop.ai.config.AiRuntimeConfig;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * AI 对外状态接口。
 * <p>
 * 真正的解析/出题/判分能力已迁到 {@link InternalAiController}，
 * 只允许服务间带内部 token 调用。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "教育 AI")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/ai")
public class AiController {

    private final AiConfigService aiConfigService;

    public AiController(AiConfigService aiConfigService) {
        this.aiConfigService = aiConfigService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "AI 是否可用")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Long userId = UserContext.get();
        AiRuntimeConfig config = aiConfigService.currentForUser(userId);
        Map<String, Object> view = aiConfigService.currentView(userId);
        Map<String, Object> status = new java.util.LinkedHashMap<>();
        status.put("usable", config.usable());
        status.put("model", config.model());
        status.put("baseUrl", config.baseUrl());
        status.put("keySet", config.apiKey() != null && !config.apiKey().isBlank());
        status.put("source", view.get("source"));
        status.put("usingGlobal", view.get("usingGlobal"));
        status.put("updatedAt", config.updatedAt());
        return Result.ok(status);
    }
}

package com.studyloop.ai.controller;

import com.studyloop.ai.config.AiConfigService;
import com.studyloop.ai.config.AiRuntimeConfig;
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
@Tag(name = "教育 AI")
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiConfigService aiConfigService;

    public AiController(AiConfigService aiConfigService) {
        this.aiConfigService = aiConfigService;
    }

    @Operation(summary = "AI 是否可用")
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        AiRuntimeConfig config = aiConfigService.current();
        Map<String, Object> status = new java.util.LinkedHashMap<>();
        status.put("usable", config.usable());
        status.put("model", config.model());
        status.put("baseUrl", config.baseUrl());
        status.put("keySet", config.apiKey() != null && !config.apiKey().isBlank());
        status.put("source", config.fromDb() ? "数据库" : "环境变量");
        status.put("updatedAt", config.updatedAt());
        return Result.ok(status);
    }
}

package com.studyloop.content.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.Map;

@FeignClient(name = "ai-service", contextId = "aiAssessmentClient", path = "/api/internal/ai")
public interface AiAssessmentClient {

    @PostMapping("/extract-assessment")
    Result<JsonNode> extract(@RequestHeader("X-User-Id") Long userId,
                             @RequestBody Map<String, Object> body);
}

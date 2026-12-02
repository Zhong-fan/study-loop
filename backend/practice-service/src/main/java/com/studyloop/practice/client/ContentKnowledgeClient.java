package com.studyloop.practice.client;

import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

@FeignClient(name = "content-service", contextId = "contentKnowledgeClient", path = "/api/knowledge")
public interface ContentKnowledgeClient {

    @GetMapping("/by-course")
    Result<List<Map<String, Object>>> byCourse(@RequestHeader("X-User-Id") Long userId,
                                               @RequestParam Long courseId);

    @GetMapping("/evidence")
    Result<List<Map<String, Object>>> evidence(@RequestHeader("X-User-Id") Long userId,
                                               @RequestParam Long courseId);
}

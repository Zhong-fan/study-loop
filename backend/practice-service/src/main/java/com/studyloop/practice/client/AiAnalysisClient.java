package com.studyloop.practice.client;

import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

// [注解] @FeignClient：声明式服务间客户端：按 name 通过 Nacos 发现目标服务，path 固定远端接口前缀，contextId 区分同一服务的多个客户端；Service 注入后将其当本地接口调用，但底层仍是 HTTP，不跨服务直连数据库。
@FeignClient(name = "ai-service", contextId = "aiAnalysisClient", path = "/api/internal/ai")
public interface AiAnalysisClient {
    // [注解] @PostMapping：Feign 客户端的 POST 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 POST 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @PostMapping("/rewrite-analysis")
    // [注解] @RequestBody：Feign 请求体：把参数对象按 JSON 序列化后发送给目标服务；它属于服务间 HTTP 契约，不是数据库实体，也不意味着目标服务可以跨库访问。
    Result<String> rewrite(@RequestBody Map<String, Object> body);
}

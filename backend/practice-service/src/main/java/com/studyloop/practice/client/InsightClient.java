package com.studyloop.practice.client;

import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * 和覆盖服务交互：查今天该练哪些知识点、判分后回写结果。
 * <p>
 * 返回值统一用 Result 包着 —— 直接写裸类型会反序列化失败。
 */
// [注解] @FeignClient：声明式服务间客户端：按 name 通过 Nacos 发现目标服务，path 固定远端接口前缀，contextId 区分同一服务的多个客户端；Service 注入后将其当本地接口调用，但底层仍是 HTTP，不跨服务直连数据库。
@FeignClient(name = "insight-service")
public interface InsightClient {

    // [注解] @PostMapping：Feign 客户端的 POST 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 POST 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @PostMapping("/api/internal/insight/attempts")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    // [注解] @RequestBody：Feign 请求体：把参数对象按 JSON 序列化后发送给目标服务；它属于服务间 HTTP 契约，不是数据库实体，也不意味着目标服务可以跨库访问。
    Result<MasteryDue> record(@RequestHeader("X-User-Id") Long userId, @RequestBody AttemptPayload payload);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/api/insight/due")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<MasteryDue>> due(@RequestHeader("X-User-Id") Long userId,
                                // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                @RequestParam(value = "courseId", required = false) Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/api/insight/summary")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<Map<String, Object>> summary(@RequestHeader("X-User-Id") Long userId,
                                       // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                       @RequestParam(value = "courseId", required = false) Long courseId);
}

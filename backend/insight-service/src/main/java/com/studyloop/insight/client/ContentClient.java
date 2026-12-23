package com.studyloop.insight.client;

import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 调内容服务拿知识点总数，用于算覆盖率。
 * <p>
 * 跨服务只传 id 和计数，不共享实体。
 * 注意返回值是 Result 包装：Feign 直接按 long 解析会因为外层是对象而失败。
 */
// [注解] @FeignClient：声明式服务间客户端：按 name 通过 Nacos 发现目标服务，path 固定远端接口前缀，contextId 区分同一服务的多个客户端；Service 注入后将其当本地接口调用，但底层仍是 HTTP，不跨服务直连数据库。
@FeignClient(name = "content-service")
public interface ContentClient {

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/api/knowledge/count")
    // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
    Result<Long> countKnowledge(@RequestParam("courseId") Long courseId,
                                // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
                                @RequestHeader("X-User-Id") Long userId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/api/knowledge/count-all")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<Long> countAllKnowledge(@RequestHeader("X-User-Id") Long userId);
}

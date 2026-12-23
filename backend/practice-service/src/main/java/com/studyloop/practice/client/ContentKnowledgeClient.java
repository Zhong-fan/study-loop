package com.studyloop.practice.client;

import com.studyloop.common.result.Result;
import com.studyloop.contract.KnowledgeEvidence;
import com.studyloop.contract.KnowledgeSummary;
import com.studyloop.contract.KnowledgeTopicSummary;
import com.studyloop.contract.KnowledgeChainSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

// [注解] @FeignClient：声明式服务间客户端：按 name 通过 Nacos 发现目标服务，path 固定远端接口前缀，contextId 区分同一服务的多个客户端；Service 注入后将其当本地接口调用，但底层仍是 HTTP，不跨服务直连数据库。
@FeignClient(name = "content-service", contextId = "contentKnowledgeClient", path = "/api/internal/content/knowledge")
public interface ContentKnowledgeClient {

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/by-course")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<KnowledgeSummary>> byCourse(@RequestHeader("X-User-Id") Long userId,
                                            // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                            @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/outline-scope")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<Map<String, Object>> outlineScope(@RequestHeader("X-User-Id") Long userId,
                                             // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                             @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/teacher-scope")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<Map<String, Object>> teacherScope(@RequestHeader("X-User-Id") Long userId,
                                             // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                             @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/evidence")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<KnowledgeEvidence>> evidence(@RequestHeader("X-User-Id") Long userId,
                                             // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                             @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/topics")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<KnowledgeTopicSummary>> topics(@RequestHeader("X-User-Id") Long userId,
                                               // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                               @RequestParam Long courseId,
                                               // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                               @RequestParam Long chapterId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/chains/all")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<KnowledgeChainSummary>> allChains(@RequestHeader("X-User-Id") Long userId,
                                                  // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                                  @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/chains/count")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<Long> chainCount(@RequestHeader("X-User-Id") Long userId,
                            // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                            @RequestParam Long courseId);

    // [注解] @GetMapping：Feign 客户端的 GET 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 GET 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @GetMapping("/chains")
    // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
    Result<List<KnowledgeChainSummary>> chains(@RequestHeader("X-User-Id") Long userId,
                                               // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                               @RequestParam Long courseId,
                                               // [注解] @RequestParam：Feign 请求的 query 参数声明：Feign 把该参数编码到远端 URL；这是跨服务方法签名的一部分，不是本地 Controller 的参数绑定。
                                               @RequestParam Long chapterId);
}

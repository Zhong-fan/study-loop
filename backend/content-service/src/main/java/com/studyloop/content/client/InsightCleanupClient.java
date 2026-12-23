package com.studyloop.content.client;

import com.studyloop.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * 通知覆盖服务清理数据。
 * <p>
 * 删除知识点后，它的 mastery 记录就没有意义了；不清理的话覆盖率里的
 * "练过 / 已掌握" 会把已经不存在的知识点算进去。
 * 调用失败只记日志：知识点已经删了，不该因为清理失败而回滚。
 */
// [注解] @FeignClient：声明式服务间客户端：按 name 通过 Nacos 发现目标服务，path 固定远端接口前缀，contextId 区分同一服务的多个客户端；Service 注入后将其当本地接口调用，但底层仍是 HTTP，不跨服务直连数据库。
@FeignClient(name = "insight-service")
public interface InsightCleanupClient {

    // [注解] @DeleteMapping：Feign 客户端的 DELETE 声明：代理按服务名经 Nacos 找到目标实例，把请求发到远端的 DELETE 端点；它声明的是跨服务 HTTP 契约，不会直接访问对方数据库。
    @DeleteMapping("/api/internal/insight/mastery/knowledge/{knowledgeId}")
    // [注解] @PathVariable：Feign 请求的路径变量：Feign 用实参替换远端 URL 中的占位符；目标端由对应 Controller 的路径变量接收。
    Result<Void> deleteMastery(@PathVariable("knowledgeId") Long knowledgeId,
                               // [注解] @RequestHeader：Feign 请求头：把 X-User-Id 等身份或内部调用头显式带到下游；下游的过滤器/拦截器据此建立 UserContext，而不是让下游重新解析登录 token。
                               @RequestHeader("X-User-Id") Long userId);
}

package com.studyloop.content.controller;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import com.studyloop.content.service.KnowledgeChainService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "知识串")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/knowledge/chains")
public class KnowledgeChainController {
    private final KnowledgeChainService chainService;

    public KnowledgeChainController(KnowledgeChainService chainService) {
        this.chainService = chainService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "把章节主题归并成知识串/单点知识")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/consolidate")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Map<String, Object>> consolidate(@RequestParam Long courseId, @RequestParam Long chapterId) {
        return Result.ok(chainService.consolidate(UserContext.requireContentOwnerId(), courseId, chapterId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "章节知识串列表")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<Map<String, Object>>> list(@RequestParam Long courseId, @RequestParam Long chapterId) {
        return Result.ok(chainService.list(UserContext.requireContentOwnerId(), courseId, chapterId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "课程知识串数量汇总")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/summary")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Map<String, Object>> summary(@RequestParam Long courseId) {
        return Result.ok(chainService.summary(UserContext.requireContentOwnerId(), courseId));
    }
}
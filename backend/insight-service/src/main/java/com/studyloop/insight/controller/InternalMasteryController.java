package com.studyloop.insight.controller;

import com.studyloop.common.result.Result;
import com.studyloop.insight.dto.AttemptRequest;
import com.studyloop.insight.service.MasteryService;
import com.studyloop.insight.vo.MasteryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 只供 practice/content 通过内部 token 调用。
 * 不在网关路由内，避免学生直接伪造掌握度或删除他人的掌握记录。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "覆盖写接口（内部）")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/internal/insight")
public class InternalMasteryController {

    private final MasteryService masteryService;

    public InternalMasteryController(MasteryService masteryService) {
        this.masteryService = masteryService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "记一次作答结果（练习服务判分后回调）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/attempts")
    // [注解] @RequestHeader：读取 HTTP 请求头：网关和上游 Feign 透传的身份/内部调用头在这里进入当前服务；业务层只信任这条服务边界链路，不信任请求体里的 userId。
    public Result<MasteryVO> record(@RequestHeader("X-User-Id") Long userId,
                                    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
                                    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
                                    @RequestBody @Valid AttemptRequest request) {
        if (request.getDetails() != null && !request.getDetails().isEmpty()) {
            return Result.ok(masteryService.recordDetails(userId, request.getCourseId(),
                    request.getAttemptId(), request.getDetails()));
        }
        if (request.getKnowledgeId() == null || request.getCorrect() == null) {
            throw new com.studyloop.common.exception.BizException(
                    com.studyloop.common.result.ErrorCode.PARAM_ERROR, "knowledgeId 与 correct 不能为空");
        }
        return Result.ok(masteryService.record(userId, request.getKnowledgeId(),
                request.getCourseId(), request.getCorrect()));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "知识点删除后清理掌握记录（服务间调用）")
    // [注解] @DeleteMapping：HTTP DELETE 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于删除，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @DeleteMapping("/mastery/knowledge/{knowledgeId}")
    // [注解] @RequestHeader：读取 HTTP 请求头：网关和上游 Feign 透传的身份/内部调用头在这里进入当前服务；业务层只信任这条服务边界链路，不信任请求体里的 userId。
    public Result<Void> deleteByKnowledge(@RequestHeader("X-User-Id") Long userId,
                                          // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
                                          @PathVariable Long knowledgeId) {
        masteryService.deleteByKnowledge(userId, knowledgeId);
        return Result.ok();
    }
}

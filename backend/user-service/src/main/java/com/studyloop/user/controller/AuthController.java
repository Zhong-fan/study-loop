package com.studyloop.user.controller;

import com.studyloop.user.dto.LoginRequest;
import com.studyloop.user.dto.RegisterRequest;
import com.studyloop.user.service.AuthService;
import com.studyloop.user.vo.LoginVO;
import com.studyloop.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 账号接口。
 * <p>
 * 登录和注册不需要 token，所以它们在网关的白名单里。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "账号")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "注册")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/register")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<Long> register(@RequestBody @Valid RegisterRequest request) {
        return Result.ok(authService.register(request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "登录")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/login")
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    // [注解] @Valid：触发 Jakarta Bean Validation：对 DTO 上的 @NotBlank、@Size 等规则求值；在 Controller 入参边界拦住非法请求，失败由 GlobalExceptionHandler 统一转成 Result，Service 不接收脏数据。
    public Result<LoginVO> login(@RequestBody @Valid LoginRequest request, HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        String clientIp = forwarded == null || forwarded.isBlank()
                ? http.getRemoteAddr()
                : forwarded.split(",")[0].trim();
        return Result.ok(authService.login(request, clientIp));
    }
}

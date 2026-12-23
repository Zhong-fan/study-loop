package com.studyloop.content.controller;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import com.studyloop.content.dto.ExamCreateRequest;
import com.studyloop.content.vo.ExamItemVO;
import com.studyloop.content.vo.ExamSummaryVO;
import com.studyloop.content.service.ExamService;
import com.studyloop.contract.ExamFrequency;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "真题")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/exams")
public class ExamController {

    private final ExamService examService;

    public ExamController(ExamService examService) {
        this.examService = examService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "我的试卷列表")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<ExamSummaryVO>> list(@RequestParam(required = false) Long courseId) {
        return Result.ok(examService.list(UserContext.requireContentOwnerId(), courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "新建试卷")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping
    // [注解] @RequestBody：读取 HTTP JSON 请求体并反序列化为 DTO；若同一参数还标了 @Valid，Spring 会先做 Bean Validation。Controller 只完成协议转换，业务层不接收原始 JSON，也不直接访问数据库。
    public Result<Long> create(@RequestBody ExamCreateRequest request) {
        return Result.ok(examService.create(UserContext.requireContentOwnerId(), request));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "删除试卷")
    // [注解] @DeleteMapping：HTTP DELETE 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于删除，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @DeleteMapping("/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Void> delete(@PathVariable Long id) {
        examService.delete(UserContext.requireContentOwnerId(), id);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "从资料抽题导入")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/{id}/import")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Map<String, Object>> importItems(@PathVariable Long id, @RequestParam Long materialId) {
        return Result.ok(examService.importItems(UserContext.requireContentOwnerId(), id, materialId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "整卷题目明细")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/items")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<List<ExamItemVO>> items(@PathVariable Long id) {
        return Result.ok(examService.items(UserContext.requireContentOwnerId(), id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "知识点分布")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/distribution")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Map<String, Object>> distribution(@PathVariable Long id) {
        return Result.ok(examService.distribution(UserContext.requireContentOwnerId(), id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "真题频次（给预测模型用）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/weighted")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<ExamFrequency>> weighted(@RequestParam Long courseId) {
        return Result.ok(examService.weighted(UserContext.requireContentOwnerId(), courseId));
    }
}

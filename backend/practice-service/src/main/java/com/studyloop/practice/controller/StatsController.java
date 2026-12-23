package com.studyloop.practice.controller;

import com.studyloop.common.result.Result;
import com.studyloop.practice.service.StatsService;
import com.studyloop.practice.vo.CalendarDayVO;
import com.studyloop.practice.vo.DailyStatsVO;
import com.studyloop.practice.vo.StatsOverviewVO;
import com.studyloop.practice.vo.TrendPointVO;
import com.studyloop.practice.vo.WeakChapterVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统计接口。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "统计")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/review/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "总览：题数、待复习、连续天数")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/overview")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<StatsOverviewVO> overview(@RequestParam(required = false) Long courseId) {
        return Result.ok(statsService.overview(courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "薄弱章节 Top 5")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/weak-chapters")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<WeakChapterVO>> weakChapters(@RequestParam(required = false) Long courseId) {
        return Result.ok(statsService.weakChapters(courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "复习趋势")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/trend")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<TrendPointVO>> trend(@RequestParam(defaultValue = "30") int days,
                                            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                            @RequestParam(required = false) Long courseId) {
        return Result.ok(statsService.trend(days, courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "月历：每天做了多少题、对错多少")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/calendar")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<CalendarDayVO>> calendar(@RequestParam String month,
                                                // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                                @RequestParam(required = false) Long courseId) {
        return Result.ok(statsService.calendar(month, courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "某天的学习汇总和错题")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/daily")
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<DailyStatsVO> daily(@RequestParam String date,
                                      // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                      @RequestParam(required = false) Long courseId) {
        return Result.ok(statsService.daily(date, courseId));
    }
}

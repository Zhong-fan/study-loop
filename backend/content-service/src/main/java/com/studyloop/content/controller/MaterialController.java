package com.studyloop.content.controller;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import com.studyloop.content.service.MaterialPageService;
import com.studyloop.content.service.MaterialParseService;
import com.studyloop.content.service.PageAiParseTaskService;
import com.studyloop.content.service.TocSplitService;
import com.studyloop.content.service.KnowledgeExtractTaskService;
import com.studyloop.content.entity.Material;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.service.MaterialService;
import com.studyloop.content.service.MaterialSourceScopeService;
import com.studyloop.content.storage.LocalFileStorage;
import com.studyloop.content.vo.DownloadFile;
import com.studyloop.content.vo.MaterialPageVO;
import com.studyloop.content.vo.MaterialVO;
import com.studyloop.content.vo.PageSearchHitVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 资料接口。
 * <p>
 * 上传用 multipart/form-data，下载直接返回文件流，
 * 这两个接口不能套 Result，否则前端拿到的是 JSON 而不是文件。
 */
// [注解] @Tag：OpenAPI 文档分组标签：只用于接口文档，不是权限或业务分组；服务边界仍由 Gateway 路由和各微服务的 Controller 划分。
@Tag(name = "资料")
// [注解] @RestController：Controller 层 Bean：在 Spring MVC 中把 HTTP 请求映射到方法并返回 JSON（多数包成 Result，文件下载等可返回流）；请求可来自 Gateway 或服务间 Feign 内部调用，本类主要做协议适配，业务通常交给 Service，数据访问始终限于本服务。
@RestController
// [注解] @RequestMapping：Controller 类级路由前缀：和具体 @GetMapping/@PostMapping 拼成完整路径；请求经 Gateway 或上游 Feign 到达本服务后，由 Spring MVC 按这个前缀和 HTTP 方法匹配。
@RequestMapping("/api/materials")
public class MaterialController {

    private final MaterialService materialService;
    private final MaterialPageService pageService;
    private final PageAiParseTaskService pageParseTaskService;
    private final TocSplitService tocSplitService;
    private final KnowledgeExtractTaskService knowledgeTaskService;
    private final MaterialMapper materialMapper;
    private final MaterialSourceScopeService sourceScopeService;

    public MaterialController(MaterialService materialService, MaterialPageService pageService,
                              PageAiParseTaskService pageParseTaskService,
                                 TocSplitService tocSplitService,
                                 KnowledgeExtractTaskService knowledgeTaskService,
                                 MaterialMapper materialMapper,
                                 MaterialSourceScopeService sourceScopeService) {
        this.materialService = materialService;
        this.pageService = pageService;
        this.pageParseTaskService = pageParseTaskService;
        this.tocSplitService = tocSplitService;
        this.knowledgeTaskService = knowledgeTaskService;
        this.materialMapper = materialMapper;
        this.sourceScopeService = sourceScopeService;
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "上传资料")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Long> upload(@RequestParam Long courseId,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam(required = false) Long chapterId,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam(required = false) String title,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam("file") MultipartFile file,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam(defaultValue = "false") boolean teacherProvided,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam(required = false) String sourceType,
                               // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                               @RequestParam(required = false) String sourceScope) {
        return Result.ok(materialService.upload(
                courseId, chapterId, title, file, teacherProvided, sourceType, sourceScope));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "查询某门课的资料列表")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<MaterialVO>> list(@RequestParam Long courseId) {
        return Result.ok(materialService.listByCourse(courseId));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "标记资料是否为老师提供")
    // [注解] @PutMapping：HTTP PUT 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于更新，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PutMapping("/{id}/teacher-provided")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Void> markTeacherProvided(@PathVariable Long id,
                                            // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
                                            @RequestParam boolean value) {
        materialService.markTeacherProvided(id, value);
        sourceScopeService.refreshAfterChange(id);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "更新资料来源：老师提供 / 自己找的 / 待确认")
    // [注解] @PutMapping：HTTP PUT 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于更新，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PutMapping("/{id}/source-scope")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<Void> updateSourceScope(@PathVariable Long id, @RequestParam String scope) {
        materialService.updateSourceScope(id, scope);
        sourceScopeService.refreshAfterChange(id);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "删除资料")
    // [注解] @DeleteMapping：HTTP DELETE 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于删除，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @DeleteMapping("/{id}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Void> delete(@PathVariable Long id) {
        materialService.delete(id);
        return Result.ok();
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "下载资料")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/download")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        DownloadFile file = materialService.download(id);

        // 中文文件名要编码，否则浏览器下载下来是乱码
        String encoded = URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentLength(file.size())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new InputStreamResource(file.stream()));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "预览资料（浏览器内直接打开，不下载）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/preview")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public ResponseEntity<Resource> preview(@PathVariable Long id) {
        DownloadFile file = materialService.download(id);
        String encoded = URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8).replace("+", "%20");

        // inline 让浏览器直接渲染：PDF 和图片能看，zip 这类仍会变成下载
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + encoded)
                .contentLength(file.size())
                .contentType(MediaType.parseMediaType(contentTypeOf(file.fileName())))
                .body(new InputStreamResource(file.stream()));
    }

    /** 按后缀给浏览器一个能识别的类型，认不出来就当二进制流 */
    private String contentTypeOf(String fileName) {
        String ext = LocalFileStorage.getExtension(fileName);
        switch (ext) {
            case "pdf":
                return "application/pdf";
            case "png":
                return "image/png";
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "webp":
                return "image/webp";
            case "txt":
            case "md":
                return "text/plain;charset=UTF-8";
            default:
                return "application/octet-stream";
        }
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "OCR 识别（未配置引擎时返回失败任务，前端降级为图片浏览）")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/{id}/ocr")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Map<String, Object>> ocr(@PathVariable Long id) {
        return Result.ok(materialService.requestOcr(id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "查看资料逐页文字（PDF 解析结果）")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/pages")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<List<MaterialPageVO>> pages(@PathVariable Long id) {
        return Result.ok(pageService.listByMaterial(id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "在资料文字里搜关键词")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/search")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    // [注解] @RequestParam：绑定 Controller 的 query/form 参数（含 required/defaultValue 规则）；由 Spring MVC 在协议层解析，绑定过程不访问数据库，后续校验与处理在当前服务内完成。
    public Result<List<PageSearchHitVO>> search(@PathVariable Long id, @RequestParam String keyword) {
        return Result.ok(pageService.search(id, keyword));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "按 PDF 目录拆章：创建章节并给页打 chapter_id")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/{id}/split-toc")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<java.util.List<Long>> splitToc(@PathVariable Long id) {
        Long userId = UserContext.requireContentOwnerId();
        java.util.List<Long> chapterIds = tocSplitService.split(userId, id);
        Material material = materialMapper.selectById(id);
        if (material != null && chapterIds.size() > 1) {
            for (Long chapterId : chapterIds) {
                knowledgeTaskService.start(userId, material.getCourseId(), chapterId, id);
            }
        }
        return Result.ok(chapterIds);
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "上传后的文字层解析状态")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/{id}/parse-status")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Map<String, Object>> parseStatus(@PathVariable Long id) {
        return Result.ok(materialService.parseStatus(id));
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "页面解析：创建异步任务，前端轮询 /materials/page-parse/tasks/{taskId}")
    // [注解] @PostMapping：HTTP POST 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于提交/创建，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @PostMapping("/{id}/parse")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Map<String, Object>> parse(@PathVariable Long id) {
        Long userId = com.studyloop.common.context.UserContext.requireContentOwnerId();
        Long taskId = pageParseTaskService.start(userId, id);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("taskId", taskId);
        result.put("status", "PENDING");
        return Result.ok(result);
    }

    // [注解] @Operation：OpenAPI 文档摘要：只用来生成接口说明和联调文档，不参与 Spring 路由、鉴权或业务；真实入口由同一方法上的 @GetMapping/@PostMapping 等路由映射决定。
    @Operation(summary = "查询页面解析任务")
    // [注解] @GetMapping：HTTP GET 入口：请求可由 Gateway 路由到本服务（白名单接口免 token，其余先鉴权），也可由上游 Feign 直接调用本服务的内部接口；Spring MVC 按方法映射匹配，本层做参数/响应转换。这里用于读取，具体校验与数据访问在当前服务内完成，不跨服务访问数据库。
    @GetMapping("/page-parse/tasks/{taskId}")
    // [注解] @PathVariable：绑定 URL 路径占位符（如 /{id}）到方法参数；Spring MVC 在 Controller 层解析，后续校验与业务处理在当前服务内完成。
    public Result<Map<String, Object>> pageParseTask(@PathVariable Long taskId) {
        return Result.ok(pageParseTaskService.get(
                com.studyloop.common.context.UserContext.requireContentOwnerId(), taskId));
    }
}


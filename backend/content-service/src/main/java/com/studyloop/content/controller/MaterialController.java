package com.studyloop.content.controller;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import com.studyloop.content.service.MaterialPageService;
import com.studyloop.content.service.MaterialParseService;
import com.studyloop.content.service.PageAiParseTaskService;
import com.studyloop.content.service.MaterialService;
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
@Tag(name = "资料")
@RestController
@RequestMapping("/api/materials")
public class MaterialController {

    private final MaterialService materialService;
    private final MaterialPageService pageService;
    private final PageAiParseTaskService pageParseTaskService;

    public MaterialController(MaterialService materialService, MaterialPageService pageService,
                              PageAiParseTaskService pageParseTaskService) {
        this.materialService = materialService;
        this.pageService = pageService;
        this.pageParseTaskService = pageParseTaskService;
    }

    @Operation(summary = "上传资料")
    @PostMapping
    public Result<Long> upload(@RequestParam Long courseId,
                               @RequestParam(required = false) Long chapterId,
                               @RequestParam(required = false) String title,
                               @RequestParam("file") MultipartFile file) {
        return Result.ok(materialService.upload(courseId, chapterId, title, file));
    }

    @Operation(summary = "查询某门课的资料列表")
    @GetMapping
    public Result<List<MaterialVO>> list(@RequestParam Long courseId) {
        return Result.ok(materialService.listByCourse(courseId));
    }

    @Operation(summary = "删除资料")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        materialService.delete(id);
        return Result.ok();
    }

    @Operation(summary = "下载资料")
    @GetMapping("/{id}/download")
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

    @Operation(summary = "预览资料（浏览器内直接打开，不下载）")
    @GetMapping("/{id}/preview")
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

    @Operation(summary = "OCR 识别（未配置引擎时返回失败任务，前端降级为图片浏览）")
    @PostMapping("/{id}/ocr")
    public Result<Map<String, Object>> ocr(@PathVariable Long id) {
        return Result.ok(materialService.requestOcr(id));
    }

    @Operation(summary = "查看资料逐页文字（PDF 解析结果）")
    @GetMapping("/{id}/pages")
    public Result<List<MaterialPageVO>> pages(@PathVariable Long id) {
        return Result.ok(pageService.listByMaterial(id));
    }

    @Operation(summary = "在资料文字里搜关键词")
    @GetMapping("/{id}/search")
    public Result<List<PageSearchHitVO>> search(@PathVariable Long id, @RequestParam String keyword) {
        return Result.ok(pageService.search(id, keyword));
    }

    @Operation(summary = "上传后的文字层解析状态")
    @GetMapping("/{id}/parse-status")
    public Result<Map<String, Object>> parseStatus(@PathVariable Long id) {
        return Result.ok(materialService.parseStatus(id));
    }

    @Operation(summary = "页面解析：创建异步任务，前端轮询 /materials/page-parse/tasks/{taskId}")
    @PostMapping("/{id}/parse")
    public Result<Map<String, Object>> parse(@PathVariable Long id) {
        Long userId = com.studyloop.common.context.UserContext.requireContentOwnerId();
        Long taskId = pageParseTaskService.start(userId, id);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("taskId", taskId);
        result.put("status", "PENDING");
        return Result.ok(result);
    }

    @Operation(summary = "查询页面解析任务")
    @GetMapping("/page-parse/tasks/{taskId}")
    public Result<Map<String, Object>> pageParseTask(@PathVariable Long taskId) {
        return Result.ok(pageParseTaskService.get(
                com.studyloop.common.context.UserContext.requireContentOwnerId(), taskId));
    }
}

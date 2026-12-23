package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.common.result.Result;
import com.studyloop.content.client.AiMaterialClient;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 解析完成后的自动组织：
 * 未选择分类 → AI 识别资料类型（失败才用关键词兜底）；
 * 主学习资料按文件成章：一份 PPT/课件只对应一个章，不再把页内小标题拆成多章。
 * 复习提纲不新增章节，优先复用它页面已经归属的课本章节。
 * 学生不需要提前知道或选择章节。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialOrganizeService {

    private static final Logger LOG = LoggerFactory.getLogger(MaterialOrganizeService.class);
    private static final Set<String> SOURCE_TYPES = Set.of(
            "LECTURE", "ASSIGNMENT", "LAB", "REVIEW", "SYLLABUS", "TEXTBOOK", "AUTO");

    private final MaterialMapper materialMapper;
    private final MaterialPageMapper pageMapper;
    private final TocSplitService tocSplitService;
    private final AiMaterialClient aiMaterialClient;

    public MaterialOrganizeService(MaterialMapper materialMapper, MaterialPageMapper pageMapper,
                                   TocSplitService tocSplitService, AiMaterialClient aiMaterialClient) {
        this.materialMapper = materialMapper;
        this.pageMapper = pageMapper;
        this.tocSplitService = tocSplitService;
        this.aiMaterialClient = aiMaterialClient;
    }

    /**
     * @return 需要自动抽取知识点的章节；作业/实验等非主学习资料返回空
     */
    public List<Long> organize(Long userId, Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())) {
            return List.of();
        }
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .eq("material_id", materialId)
                .eq("user_id", userId)
                .orderByAsc("page_no"));

        String sourceType = material.getSourceType();
        if (sourceType == null || sourceType.isBlank() || "AUTO".equalsIgnoreCase(sourceType)) {
            sourceType = resolveSourceType(material, pages);
            material.setSourceType(sourceType);
        }
        // 大纲/复习重点固定属于老师内容；老师标记的作业/实验也进入主学习链路。
        if (isOutlineType(sourceType)) {
            material.setSourceScope("TEACHER");
            material.setTeacherProvided(1);
        }
        material.setSourcePriority(priorityOf(sourceType, material.getTeacherProvided() == 1));

        List<Long> chapterIds = new ArrayList<>();
        if (isPrimary(material)) {
            if (isOutlineType(sourceType)) {
                // 复习提纲是后台优先级来源，不新增章节；优先复用页面已归属的课本章。
                List<Long> pageChapters = pages.stream()
                        .map(MaterialPage::getChapterId)
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList();
                if (!pageChapters.isEmpty()) {
                    chapterIds.addAll(pageChapters);
                } else {
                    Long chapterId = tocSplitService.ensureSingleChapter(material);
                    chapterIds.add(chapterId);
                    material.setChapterId(chapterId);
                }
            } else {
                // 一份 PPT/课件就是一章，不再按页内小标题拆分。
                Long chapterId = material.getChapterId();
                if (chapterId == null) {
                    chapterId = tocSplitService.ensureSingleChapter(material);
                    material.setChapterId(chapterId);
                }
                chapterIds.add(chapterId);
            }
        }
        materialMapper.updateById(material);
        return chapterIds;
    }

    private String resolveSourceType(Material material, List<MaterialPage> pages) {
        String title = material.getTitle() == null ? "" : material.getTitle();
        String fileName = material.getFileName() == null ? "" : material.getFileName();
        String fileType = material.getFileType() == null ? "" : material.getFileType();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("fileName", fileName);
        body.put("fileType", fileType);
        List<Map<String, Object>> samples = new ArrayList<>();
        for (MaterialPage page : pages.stream().limit(3).toList()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("page", page.getPageNo());
            item.put("text", page.getContent() == null ? "" : page.getContent());
            samples.add(item);
        }
        body.put("pages", samples);
        try {
            Result<JsonNode> result = aiMaterialClient.classifyMaterial(material.getUserId(), body);
            if (result != null && result.getCode() == 0 && result.getData() != null) {
                String detected = result.getData().path("sourceType").asText("").trim().toUpperCase(Locale.ROOT);
                if (SOURCE_TYPES.contains(detected) && !"AUTO".equals(detected)) {
                    return detected;
                }
            }
            if (result != null && result.getCode() != 0) {
                LOG.warn("AI 资料分类未成功 materialId={} message={}", material.getId(), result.getMessage());
            }
        } catch (Exception e) {
            LOG.warn("AI 资料分类调用失败 materialId={}: {}", material.getId(), e.getMessage());
        }
        return inferSourceType(title + " " + fileName);
    }

    private int priorityOf(String sourceType, boolean teacherProvided) {
        int priority = switch (sourceType == null ? "LECTURE" : sourceType) {
            case "SYLLABUS" -> 1;
            case "REVIEW" -> 2;
            case "LECTURE" -> 3;
            case "TEXTBOOK" -> 4;
            case "LAB" -> 6;
            case "ASSIGNMENT" -> 7;
            default -> 9;
        };
        return teacherProvided ? Math.max(1, priority - 1) : priority;
    }

    private String inferSourceType(String text) {
        String value = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (value.contains("作业") || value.contains("习题") || value.contains("答案") || value.contains("作业本")) {
            return "ASSIGNMENT";
        }
        if (value.contains("实验") || value.contains("lab") || value.contains("实训")) {
            return "LAB";
        }
        if (value.contains("复习提纲") || value.contains("复习") || value.contains("提纲")) {
            return "REVIEW";
        }
        if (value.contains("教学大纲") || value.contains("授课计划") || value.contains("大纲")) {
            return "SYLLABUS";
        }
        if (value.contains("教材") || value.contains("textbook")) {
            return "TEXTBOOK";
        }
        return "LECTURE";
    }

    private boolean isPrimary(Material material) {
        String sourceType = material.getSourceType();
        if (isOutlineType(sourceType)) {
            return true;
        }
        if (!"LECTURE".equals(sourceType) && !"TEXTBOOK".equals(sourceType)
                && !"ASSIGNMENT".equals(sourceType) && !"LAB".equals(sourceType)) {
            return false;
        }
        // 只有确认是老师提供的课件/教材/作业/实验才进入自动建章和知识点抽取；
        // 自己找的、待确认的只作为资料保存，后续在前端改为老师提供时再自动建章。
        return isTeacherScope(material);
    }

    private boolean isTeacherScope(Material material) {
        String scope = material.getSourceScope();
        return "TEACHER".equalsIgnoreCase(scope)
                || (scope == null && Integer.valueOf(1).equals(material.getTeacherProvided()));
    }

    private boolean isOutlineType(String sourceType) {
        return "REVIEW".equalsIgnoreCase(sourceType) || "SYLLABUS".equalsIgnoreCase(sourceType);
    }
}

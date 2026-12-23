package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.content.client.PracticePrepareClient;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 修改资料来源后的后台联动。
 * <p>
 * 资料来源变了，学习范围就变了：之前因为是自己找的/待确认而没有建章的资料，
 * 现在可能变成主学习资料；之前已有的老师资料也可能被移出范围。
 * 这里同步整理章节、补知识点任务、保留老师作业原题，并重排课程出题计划。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialSourceScopeService {

    private static final Logger LOG = LoggerFactory.getLogger(MaterialSourceScopeService.class);

    private final MaterialMapper materialMapper;
    private final MaterialPageMapper pageMapper;
    private final TocSplitService tocSplitService;
    private final MaterialOrganizeService organizeService;
    private final KnowledgeMapper knowledgeMapper;
    private final KnowledgeExtractTaskService knowledgeTaskService;
    private final TeacherExerciseImportTaskService exerciseImportTaskService;
    private final PracticePrepareClient prepareClient;

    public MaterialSourceScopeService(MaterialMapper materialMapper,
                                      MaterialPageMapper pageMapper,
                                      TocSplitService tocSplitService,
                                      MaterialOrganizeService organizeService,
                                      KnowledgeMapper knowledgeMapper,
                                      KnowledgeExtractTaskService knowledgeTaskService,
                                      TeacherExerciseImportTaskService exerciseImportTaskService,
                                      PracticePrepareClient prepareClient) {
        this.materialMapper = materialMapper;
        this.pageMapper = pageMapper;
        this.tocSplitService = tocSplitService;
        this.organizeService = organizeService;
        this.knowledgeMapper = knowledgeMapper;
        this.knowledgeTaskService = knowledgeTaskService;
        this.exerciseImportTaskService = exerciseImportTaskService;
        this.prepareClient = prepareClient;
    }

    public void refreshAfterChange(Long materialId) {
        Long userId = UserContext.requireContentOwnerId();
        Material material = materialMapper.selectById(materialId);
        if (material == null || Integer.valueOf(1).equals(material.getDeleted())
                || !userId.equals(material.getUserId())) {
            return;
        }

        List<Long> chapters;
        try {
            chapters = organizeService.organize(userId, materialId);
        } catch (Exception e) {
            LOG.warn("资料来源变更后整理章节失败 materialId={}: {}", materialId, e.getMessage());
            chapters = List.of();
        }

        // 以“实际有内容的页面所属章节”为准。旧数据可能存在资料默认章节与页面章节不一致，
        // 或页面根本没有 chapter_id；按默认章节启动抽取只会得到“没有已解析的页面”。
        List<Long> pageChapters = repairAndCollectPageChapters(material, userId, chapters);

        boolean startedKnowledge = false;
        for (Long chapterId : pageChapters) {
            try {
                long existing = knowledgeMapper.selectCount(new QueryWrapper<Knowledge>()
                        .eq("user_id", userId)
                        .eq("course_id", material.getCourseId())
                        .eq("material_id", materialId)
                        .eq("chapter_id", chapterId)
                        .eq("deleted", 0));
                if (existing == 0) {
                    knowledgeTaskService.start(userId, material.getCourseId(), chapterId, materialId);
                    startedKnowledge = true;
                }
            } catch (Exception e) {
                LOG.warn("资料来源变更后创建知识点任务失败 materialId={} chapterId={}: {}",
                        materialId, chapterId, e.getMessage());
            }
        }

        // 知识点任务刚启动时等任务完成后再保留老师作业/实验原题，避免原题早于知识点落库。
        if (!startedKnowledge) {
            try {
                exerciseImportTaskService.start(userId, materialId);
            } catch (Exception e) {
                LOG.warn("资料来源变更后保留老师原题失败 materialId={}: {}", materialId, e.getMessage());
            }
        }

        try {
            prepareClient.ensurePlan(userId, material.getCourseId());
        } catch (Exception e) {
            LOG.warn("资料来源变更后重排计划失败 materialId={} courseId={}: {}",
                    materialId, material.getCourseId(), e.getMessage());
        }
    }

    /**
     * 收集真正有正文的页面所在章节；若新增为老师主资料但页面还没绑定章节，补一次兜底绑定。
     */
    private List<Long> repairAndCollectPageChapters(Material material, Long userId, List<Long> organizedChapters) {
        if (organizedChapters == null || organizedChapters.isEmpty()) {
            return List.of();
        }
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .eq("material_id", material.getId())
                .eq("user_id", userId)
                .orderByAsc("page_no"));
        List<MaterialPage> contentPages = pages.stream()
                .filter(page -> page.getContent() != null && !page.getContent().isBlank())
                .toList();
        if (contentPages.isEmpty()) {
            return List.of();
        }
        boolean hasChapter = contentPages.stream().anyMatch(page -> page.getChapterId() != null);
        if (!hasChapter) {
            try {
                Long chapterId = tocSplitService.ensureSingleChapter(material);
                if (chapterId != null && !chapterId.equals(material.getChapterId())) {
                    material.setChapterId(chapterId);
                    materialMapper.updateById(material);
                }
                pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                        .eq("material_id", material.getId())
                        .eq("user_id", userId)
                        .orderByAsc("page_no"));
            } catch (Exception e) {
                LOG.warn("资料来源变更后补绑页面章节失败 materialId={}: {}", material.getId(), e.getMessage());
            }
        } else {
            Long fallback = contentPages.stream()
                    .map(MaterialPage::getChapterId)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(material.getChapterId());
            if (fallback != null) {
                try {
                    pageMapper.update(null, new UpdateWrapper<MaterialPage>()
                            .eq("material_id", material.getId())
                            .eq("user_id", userId)
                            .isNull("chapter_id")
                            .set("chapter_id", fallback));
                } catch (Exception e) {
                    LOG.warn("资料来源变更后补绑空页面章节失败 materialId={}: {}", material.getId(), e.getMessage());
                }
            }
        }
        Set<Long> chapters = new LinkedHashSet<>();
        for (MaterialPage page : pages) {
            if (page.getChapterId() != null
                    && page.getContent() != null && !page.getContent().isBlank()) {
                chapters.add(page.getChapterId());
            }
        }
        return new ArrayList<>(chapters);
    }
}

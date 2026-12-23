package com.studyloop.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.client.InsightCleanupClient;
import com.studyloop.content.dto.KnowledgeRequest;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeEvidence;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.mapper.KnowledgeEvidenceMapper;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import com.studyloop.content.service.KnowledgeService;
import com.studyloop.content.support.KnowledgeNameNormalizer;
import com.studyloop.content.vo.KnowledgeEvidenceVO;
import com.studyloop.content.vo.KnowledgeVO;
import com.studyloop.content.vo.WeightedKnowledgeVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 知识点业务。
 * <p>
 * 知识点挂在章下面，归属跟着课程走，所以每次操作都先确认章属于当前用户。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeServiceImpl.class);

    private final KnowledgeMapper knowledgeMapper;
    private final ChapterMapper chapterMapper;
    private final InsightCleanupClient insightCleanupClient;
    private final KnowledgeEvidenceMapper evidenceMapper;
    private final MaterialPageMapper pageMapper;
    private final com.studyloop.content.mapper.MaterialMapper materialMapper;

    public KnowledgeServiceImpl(KnowledgeMapper knowledgeMapper, ChapterMapper chapterMapper,
                                InsightCleanupClient insightCleanupClient,
                                KnowledgeEvidenceMapper evidenceMapper,
                                MaterialPageMapper pageMapper,
                                com.studyloop.content.mapper.MaterialMapper materialMapper) {
        this.knowledgeMapper = knowledgeMapper;
        this.chapterMapper = chapterMapper;
        this.insightCleanupClient = insightCleanupClient;
        this.evidenceMapper = evidenceMapper;
        this.pageMapper = pageMapper;
        this.materialMapper = materialMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<KnowledgeVO> listByChapter(Long chapterId) {
        checkChapter(chapterId);

        QueryWrapper<Knowledge> wrapper = new QueryWrapper<>();
        wrapper.eq("chapter_id", chapterId);
        wrapper.eq("deleted", 0);
        wrapper.orderByAsc("id");

        List<KnowledgeVO> result = new ArrayList<>();
        for (Knowledge knowledge : knowledgeMapper.selectList(wrapper)) {
            result.add(toVO(knowledge));
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<KnowledgeVO> listByCourse(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();

        QueryWrapper<Knowledge> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("course_id", courseId);
        wrapper.eq("deleted", 0);
        wrapper.orderByAsc("chapter_id").orderByAsc("id");

        List<KnowledgeVO> result = new ArrayList<>();
        for (Knowledge knowledge : knowledgeMapper.selectList(wrapper)) {
            result.add(toVO(knowledge));
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> outlineScope(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();
        List<com.studyloop.content.entity.Material> outlineMaterials = materialMapper.selectList(
                new QueryWrapper<com.studyloop.content.entity.Material>()
                        .eq("user_id", userId)
                        .eq("course_id", courseId)
                        .eq("deleted", 0)
                        .in("source_type", "REVIEW", "SYLLABUS")
                        .orderByAsc("id"));
        boolean hasReview = outlineMaterials.stream()
                .anyMatch(material -> "REVIEW".equalsIgnoreCase(material.getSourceType()));
        String preferredType = hasReview ? "REVIEW" : "SYLLABUS";
        List<Long> materialIds = outlineMaterials.stream()
                .filter(material -> preferredType.equalsIgnoreCase(material.getSourceType()))
                .map(com.studyloop.content.entity.Material::getId)
                .toList();

        List<Knowledge> knowledge = materialIds.isEmpty() ? List.of()
                : knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                        .eq("user_id", userId)
                        .eq("course_id", courseId)
                        .eq("deleted", 0)
                        .in("material_id", materialIds)
                        .orderByAsc("chapter_id")
                        .orderByAsc("id"));
        Set<Long> chapterIds = new LinkedHashSet<>();
        for (Knowledge item : knowledge) {
            if (item.getChapterId() != null) {
                chapterIds.add(item.getChapterId());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("hasOutline", !outlineMaterials.isEmpty());
        result.put("outlineType", outlineMaterials.isEmpty() ? null : preferredType);
        result.put("materialIds", materialIds);
        result.put("knowledgeIds", knowledge.stream().map(Knowledge::getId).toList());
        result.put("chapterIds", new ArrayList<>(chapterIds));
        result.put("knowledgeCount", knowledge.size());
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> teacherScope(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();
        List<com.studyloop.content.entity.Material> materials = materialMapper.selectList(
                new QueryWrapper<com.studyloop.content.entity.Material>()
                        .eq("user_id", userId)
                        .eq("course_id", courseId)
                        .eq("deleted", 0)
                        .orderByAsc("id"));
        List<com.studyloop.content.entity.Material> teacherMaterials = materials.stream()
                .filter(this::isTeacherMaterial)
                .toList();
        List<Long> teacherMaterialIds = teacherMaterials.stream()
                .map(com.studyloop.content.entity.Material::getId)
                .toList();
        Map<Long, com.studyloop.content.entity.Material> materialById = new java.util.HashMap<>();
        for (com.studyloop.content.entity.Material material : teacherMaterials) {
            materialById.put(material.getId(), material);
        }
        List<Knowledge> knowledge = teacherMaterialIds.isEmpty() ? List.of()
                : knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                        .eq("user_id", userId)
                        .eq("course_id", courseId)
                        .eq("deleted", 0)
                        .in("material_id", teacherMaterialIds)
                        .orderByAsc("chapter_id")
                        .orderByAsc("id"));

        List<Knowledge> ordered = new ArrayList<>(knowledge);
        ordered.sort(java.util.Comparator
                .comparingInt((Knowledge item) -> sourceRank(materialById.get(item.getMaterialId())))
                .thenComparing(item -> item.getChapterId() == null ? Long.MAX_VALUE : item.getChapterId())
                .thenComparingLong(Knowledge::getId));

        Map<Long, Integer> chapterRank = new java.util.HashMap<>();
        for (Knowledge item : ordered) {
            if (item.getChapterId() != null) {
                chapterRank.merge(item.getChapterId(), sourceRank(materialById.get(item.getMaterialId())), Math::min);
            }
        }
        List<Long> chapterIds = chapterRank.entrySet().stream()
                .sorted(java.util.Map.Entry.<Long, Integer>comparingByValue()
                        .thenComparing(java.util.Map.Entry::getKey))
                .map(java.util.Map.Entry::getKey)
                .toList();

        List<Long> outlineMaterialIds = teacherMaterials.stream()
                .filter(material -> isOutlineType(material.getSourceType()))
                .map(com.studyloop.content.entity.Material::getId)
                .toList();
        List<Long> outlineKnowledgeIds = ordered.stream()
                .filter(item -> sourceRank(materialById.get(item.getMaterialId())) == 1)
                .map(Knowledge::getId)
                .toList();
        List<Long> assignmentKnowledgeIds = ordered.stream()
                .filter(item -> sourceRank(materialById.get(item.getMaterialId())) == 2)
                .map(Knowledge::getId)
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("hasTeacherScope", !teacherMaterials.isEmpty());
        result.put("teacherMaterialIds", teacherMaterialIds);
        result.put("knowledgeIds", ordered.stream().map(Knowledge::getId).toList());
        result.put("chapterIds", chapterIds);
        result.put("priorityKnowledgeIds", ordered.stream().map(Knowledge::getId).toList());
        result.put("priorityChapterIds", chapterIds);
        result.put("outlineMaterialIds", outlineMaterialIds);
        result.put("outlineKnowledgeIds", outlineKnowledgeIds);
        result.put("assignmentKnowledgeIds", assignmentKnowledgeIds);
        result.put("hasOutline", !outlineMaterialIds.isEmpty());
        result.put("knowledgeCount", ordered.size());
        return result;
    }

    private boolean isTeacherMaterial(com.studyloop.content.entity.Material material) {
        if (isOutlineType(material.getSourceType())) {
            return true;
        }
        String scope = material.getSourceScope();
        if (scope != null && !scope.isBlank()) {
            return "TEACHER".equalsIgnoreCase(scope);
        }
        // 兼容尚未回填 source_scope 的旧数据。
        return Integer.valueOf(1).equals(material.getTeacherProvided());
    }

    private boolean isOutlineType(String sourceType) {
        return "REVIEW".equalsIgnoreCase(sourceType) || "SYLLABUS".equalsIgnoreCase(sourceType);
    }

    private int sourceRank(com.studyloop.content.entity.Material material) {
        if (material == null) {
            return 3;
        }
        if (isOutlineType(material.getSourceType())) {
            return 1;
        }
        if ("ASSIGNMENT".equalsIgnoreCase(material.getSourceType())
                || "LAB".equalsIgnoreCase(material.getSourceType())) {
            return 2;
        }
        return 3;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Long create(Long courseId, KnowledgeRequest request) {
        Chapter chapter = checkChapter(request.getChapterId());

        Knowledge knowledge = new Knowledge();
        knowledge.setUserId(chapter.getUserId());
        knowledge.setCourseId(courseId);
        knowledge.setChapterId(request.getChapterId());
        String name = request.getName() == null ? "" : request.getName().trim();
        String key = KnowledgeNameNormalizer.key(name);
        if (key.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "知识点名称不能为空");
        }
        ensureNotDuplicated(courseId, key, null);

        knowledge.setName(name);
        knowledge.setNameKey(key);
        knowledge.setType(request.getType() == null ? "CONCEPT" : request.getType());
        knowledge.setImportance(request.getImportance() == null ? 3 : request.getImportance());
        knowledge.setPageNo(request.getPageNo());
        knowledge.setMaterialId(request.getMaterialId());
        knowledge.setCreatedAt(LocalDateTime.now());
        knowledge.setDeleted(0L);

        knowledgeMapper.insert(knowledge);
        return knowledge.getId();
    }

    /** 同一课程下名称归一化后必须唯一，避免重复录入把权重摊薄 */
    private void ensureNotDuplicated(Long courseId, String nameKey, Long excludeId) {
        QueryWrapper<Knowledge> wrapper = new QueryWrapper<>();
        wrapper.eq("course_id", courseId);
        wrapper.eq("name_key", nameKey);
        wrapper.eq("deleted", 0);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (knowledgeMapper.selectCount(wrapper) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "同一课程下已有同名知识点，请直接用别名");
        }
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void update(Long id, KnowledgeRequest request) {
        Knowledge knowledge = findOwned(id);
        String name = request.getName() == null ? "" : request.getName().trim();
        String key = KnowledgeNameNormalizer.key(name);
        if (key.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "知识点名称不能为空");
        }
        ensureNotDuplicated(knowledge.getCourseId(), key, id);

        knowledge.setName(name);
        knowledge.setNameKey(key);
        if (request.getType() != null) {
            knowledge.setType(request.getType());
        }
        if (request.getImportance() != null) {
            knowledge.setImportance(request.getImportance());
        }
        knowledge.setPageNo(request.getPageNo());
        knowledgeMapper.updateById(knowledge);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void delete(Long id) {
        Knowledge knowledge = findOwned(id);
        knowledge.setDeleted(1L);
        knowledgeMapper.updateById(knowledge);

        // 顺手清掉掌握记录；失败只记日志，不影响删除结果
        try {
            insightCleanupClient.deleteMastery(id, knowledge.getUserId());
        } catch (Exception e) {
            LOG.warn("清理知识点掌握记录失败，knowledgeId={}: {}", id, e.getMessage());
        }
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public long countByCourse(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();

        QueryWrapper<Knowledge> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("course_id", courseId);
        wrapper.eq("deleted", 0);
        return knowledgeMapper.selectCount(wrapper);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public long countAllForCurrentUser() {
        Long userId = UserContext.requireContentOwnerId();
        return knowledgeMapper.selectCount(new QueryWrapper<Knowledge>()
                .eq("user_id", userId).eq("deleted", 0));
    }

    private Chapter checkChapter(Long chapterId) {
        Long userId = UserContext.requireContentOwnerId();

        Chapter chapter = chapterMapper.selectById(chapterId);
        if (chapter == null || chapter.getDeleted() == 1 || !userId.equals(chapter.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "章节不存在");
        }
        return chapter;
    }

    private Knowledge findOwned(Long id) {
        Long userId = UserContext.requireContentOwnerId();

        Knowledge knowledge = knowledgeMapper.selectById(id);
        if (knowledge == null || !Long.valueOf(0L).equals(knowledge.getDeleted()) || !userId.equals(knowledge.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "知识点不存在");
        }
        return knowledge;
    }

    private KnowledgeVO toVO(Knowledge knowledge) {
        KnowledgeVO vo = new KnowledgeVO();
        vo.setId(knowledge.getId());
        vo.setCourseId(knowledge.getCourseId());
        vo.setChapterId(knowledge.getChapterId());
        vo.setName(knowledge.getName());
        vo.setType(knowledge.getType());
        vo.setImportance(knowledge.getImportance());
        vo.setPageNo(knowledge.getPageNo());
        vo.setMaterialId(knowledge.getMaterialId());
        return vo;
    }
    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<KnowledgeEvidenceVO> evidenceByCourse(Long courseId) {
        List<Knowledge> list = knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                .eq("course_id", courseId)
                .eq("user_id", UserContext.requireContentOwnerId())
                .eq("deleted", 0));
        List<Long> ids = list.stream().map(Knowledge::getId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }

        List<KnowledgeEvidence> evidences = evidenceMapper.selectList(
                new QueryWrapper<KnowledgeEvidence>().in("knowledge_id", ids));

        // 一次性取证据所在页的完整文本；出题需要上下文，不能只给 80 字 quote
        java.util.List<Long> materialIds = evidences.stream()
                .map(KnowledgeEvidence::getMaterialId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        java.util.Map<String, String> pageText = new java.util.HashMap<>();
        if (!materialIds.isEmpty()) {
            for (com.studyloop.content.entity.MaterialPage page : pageMapper.selectList(
                    new QueryWrapper<com.studyloop.content.entity.MaterialPage>()
                            .in("material_id", materialIds)
                            .eq("user_id", UserContext.requireContentOwnerId()))) {
                pageText.put(page.getMaterialId() + ":" + page.getPageNo(), page.getContent());
            }
        }

        List<KnowledgeEvidenceVO> result = new ArrayList<>();
        for (KnowledgeEvidence evidence : evidences) {
            KnowledgeEvidenceVO vo = new KnowledgeEvidenceVO();
            vo.setKnowledgeId(evidence.getKnowledgeId());
            vo.setMaterialId(evidence.getMaterialId());
            vo.setPageNo(evidence.getPageNo());
            vo.setQuote(evidence.getQuote());
            vo.setSignalType(evidence.getSignalType());
            vo.setWeight(evidence.getWeight());
            if (evidence.getMaterialId() != null && evidence.getPageNo() != null) {
                vo.setPageText(pageText.get(evidence.getMaterialId() + ":" + evidence.getPageNo()));
            }
            result.add(vo);
        }
        return result;
    }
    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<WeightedKnowledgeVO> weightedByCourse(Long courseId) {
        List<Knowledge> list = knowledgeMapper.selectList(new QueryWrapper<Knowledge>()
                .eq("course_id", courseId)
                .eq("user_id", UserContext.requireContentOwnerId())
                .eq("deleted", 0));

        // 一次查出所有知识点的证据，避免按知识点逐条查（N+1）
        List<Long> ids = list.stream().map(Knowledge::getId).toList();
        java.util.Map<Long, List<KnowledgeEvidence>> evidenceMap = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            for (KnowledgeEvidence evidence : evidenceMapper.selectList(
                    new QueryWrapper<KnowledgeEvidence>().in("knowledge_id", ids))) {
                evidenceMap.computeIfAbsent(evidence.getKnowledgeId(), k -> new ArrayList<>()).add(evidence);
            }
        }

        java.util.Set<Long> teacherMaterialIds = new java.util.HashSet<>();
        java.util.Set<Long> reviewMaterialIds = new java.util.HashSet<>();
        java.util.Set<Long> syllabusMaterialIds = new java.util.HashSet<>();
        java.util.List<Long> materialIds = list.stream().map(Knowledge::getMaterialId).filter(java.util.Objects::nonNull).distinct().toList();
        if (!materialIds.isEmpty()) {
            for (com.studyloop.content.entity.Material material : materialMapper.selectList(
                    new QueryWrapper<com.studyloop.content.entity.Material>().in("id", materialIds))) {
                if (Integer.valueOf(1).equals(material.getTeacherProvided())) {
                    teacherMaterialIds.add(material.getId());
                }
                String sourceType = material.getSourceType();
                if ("REVIEW".equalsIgnoreCase(sourceType)) {
                    reviewMaterialIds.add(material.getId());
                } else if ("SYLLABUS".equalsIgnoreCase(sourceType)) {
                    syllabusMaterialIds.add(material.getId());
                }
            }
        }
        // 复习提纲比教学大纲更接近考试范围；有复习提纲时不让教学大纲一起稀释范围。
        java.util.Set<Long> outlineMaterialIds = reviewMaterialIds.isEmpty() ? syllabusMaterialIds : reviewMaterialIds;

        List<WeightedKnowledgeVO> result = new ArrayList<>();
        for (Knowledge knowledge : list) {
            List<KnowledgeEvidence> evidences = evidenceMap.getOrDefault(knowledge.getId(), List.of());

            int keyword = 0;
            int example = 0;
            int outline = 0;
            int repeat = 0;
            java.util.LinkedHashSet<Integer> pages = new java.util.LinkedHashSet<>();
            for (KnowledgeEvidence evidence : evidences) {
                String signal = evidence.getSignalType() == null ? "" : evidence.getSignalType();
                switch (signal) {
                    case "KEYWORD" -> keyword++;
                    case "EXAMPLE" -> example++;
                    case "OUTLINE" -> outline++;
                    case "REPEAT" -> repeat++;
                    default -> { }
                }
                if (evidence.getPageNo() != null) {
                    pages.add(evidence.getPageNo());
                }
            }

            int importance = knowledge.getImportance() == null ? 3 : knowledge.getImportance();
            double weight = com.studyloop.content.support.KnowledgeWeightCalculator.compute(
                    importance, keyword, example, repeat, evidences.size());
            if (knowledge.getMaterialId() != null && teacherMaterialIds.contains(knowledge.getMaterialId())) {
                weight = Math.min(1.0, weight * 1.15);
            }

            WeightedKnowledgeVO vo = new WeightedKnowledgeVO();
            vo.setKnowledgeId(knowledge.getId());
            vo.setName(knowledge.getName());
            vo.setImportance(importance);
            vo.setWeight(weight);
            vo.setEvidenceCount(evidences.size());
            vo.setKeywordCount(keyword);
            vo.setExampleCount(example);
            vo.setOutline(knowledge.getMaterialId() != null
                    && outlineMaterialIds.contains(knowledge.getMaterialId()));
            vo.setPages(pages.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")));

            // 优先挑强调词证据，其次第一条，给前端"展开原文"用
            KnowledgeEvidence top = evidences.stream()
                    .filter(e -> "KEYWORD".equals(e.getSignalType()))
                    .findFirst()
                    .orElse(evidences.isEmpty() ? null : evidences.get(0));
            if (top != null) {
                vo.setTopQuote(top.getQuote());
                vo.setTopPage(top.getPageNo());
            }
            result.add(vo);
        }

        result.sort((a, b) -> Double.compare(b.getWeight(), a.getWeight()));
        return result;
    }
}
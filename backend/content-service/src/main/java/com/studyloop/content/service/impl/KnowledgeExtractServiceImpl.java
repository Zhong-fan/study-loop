package com.studyloop.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.validate.JsonSchemaValidator;
import com.studyloop.content.client.AiKnowledgeClient;
import com.studyloop.content.entity.Knowledge;
import com.studyloop.content.entity.KnowledgeEvidence;
import com.studyloop.content.entity.KnowledgeAlias;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.KnowledgeEvidenceMapper;
import com.studyloop.content.mapper.KnowledgeAliasMapper;
import com.studyloop.content.mapper.KnowledgeMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.service.KnowledgeExtractService;
import com.studyloop.content.support.KnowledgeNameNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 知识点自动抽取。
 * <p>
 * 流程：取已解析页 → 分批调用 ai-service → 每条候选再过一次 Schema →
 * 按课程内名称去重 → 入库并写证据。
 * 全自动，不设人工确认；重复运行不会产生重复知识点。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class KnowledgeExtractServiceImpl implements KnowledgeExtractService {

    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeExtractServiceImpl.class);

    /** 每批最多几页，控制单次 prompt 长度 */
    private static final int BATCH_SIZE = 2;
    private static final int AI_THREADS = 4;

    private final MaterialPageMapper pageMapper;
    private final MaterialMapper materialMapper;
    private final ChapterMapper chapterMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final KnowledgeEvidenceMapper evidenceMapper;
    private final KnowledgeAliasMapper aliasMapper;
    private final AiKnowledgeClient aiClient;
    private final ObjectMapper objectMapper;

    public KnowledgeExtractServiceImpl(MaterialPageMapper pageMapper, MaterialMapper materialMapper,
                                       ChapterMapper chapterMapper, KnowledgeMapper knowledgeMapper,
                                       KnowledgeEvidenceMapper evidenceMapper, KnowledgeAliasMapper aliasMapper, AiKnowledgeClient aiClient,
                                       ObjectMapper objectMapper) {
        this.pageMapper = pageMapper;
        this.materialMapper = materialMapper;
        this.chapterMapper = chapterMapper;
        this.knowledgeMapper = knowledgeMapper;
        this.evidenceMapper = evidenceMapper;
        this.aliasMapper = aliasMapper;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> extract(Long userId, Long courseId, Long chapterId, Long materialId) {
        // 注意：这里故意不加 @Transactional。AI 调用可能几十秒，
        // 把整段放进事务会占着数据库连接和 evidence 行锁；入库是幂等的，失败可重跑。
        Material material = materialMapper.selectById(materialId);
        Chapter chapter = chapterMapper.selectById(chapterId);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())
                || !courseId.equals(material.getCourseId())
                || chapter == null || chapter.getDeleted() == 1 || !userId.equals(chapter.getUserId())
                || !courseId.equals(chapter.getCourseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "资料、章节或课程归属不正确");
        }

        List<MaterialPage> pages = pageMapper.selectList(new LambdaQueryWrapper<MaterialPage>()
                .eq(MaterialPage::getMaterialId, materialId)
                .eq(MaterialPage::getUserId, userId)
                .orderByAsc(MaterialPage::getPageNo));

        boolean splitByToc = pages.stream().anyMatch(p -> p.getChapterId() != null);
        List<MaterialPage> usable = pages.stream()
                .filter(p -> !splitByToc || chapterId.equals(p.getChapterId()))
                .filter(p -> p.getContent() != null && !p.getContent().isBlank())
                .toList();
        if (usable.isEmpty()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "没有已解析的页面，请先执行页面解析");
        }

        // 同一份资料重复抽取：只清掉本次命中的知识点的旧证据，
        // 不能按 material_id 全删，否则 AI 本次少返/改名会让其它知识点证据永久丢失。
        Set<Long> clearedKnowledge = new HashSet<>();

        // 归一化键 → 已有知识点；别名也进同一张索引
        Map<String, Knowledge> keyIndex = new HashMap<>();
        List<Knowledge> existingList = knowledgeMapper.selectList(new LambdaQueryWrapper<Knowledge>()
                .eq(Knowledge::getCourseId, courseId)
                .eq(Knowledge::getUserId, userId)
                .eq(Knowledge::getDeleted, 0L));
        Map<Long, Knowledge> byId = new HashMap<>();
        for (Knowledge k : existingList) {
            byId.put(k.getId(), k);
            String key = k.getNameKey() == null || k.getNameKey().isBlank()
                    ? KnowledgeNameNormalizer.key(k.getName())
                    : k.getNameKey();
            keyIndex.putIfAbsent(key, k);
        }
        if (!existingList.isEmpty()) {
            for (KnowledgeAlias alias : aliasMapper.selectList(
                    new QueryWrapper<KnowledgeAlias>().in("knowledge_id", byId.keySet()))) {
                Knowledge owner = byId.get(alias.getKnowledgeId());
                if (owner != null) {
                    keyIndex.putIfAbsent(alias.getAliasKey(), owner);
                }
            }
        }

        int created = 0;
        int duplicates = 0;
        int evidenceCount = 0;

        // 先把所有批次并发发给 AI，再在主线程按顺序入库。
        // 这样 26 页 PPT 不会被网关串行拖到 10 分钟以上，也不存在多线程写库的问题。
        List<List<MaterialPage>> batches = new ArrayList<>();
        for (int i = 0; i < usable.size(); i += BATCH_SIZE) {
            batches.add(usable.subList(i, Math.min(i + BATCH_SIZE, usable.size())));
        }

        ExecutorService pool = Executors.newFixedThreadPool(Math.min(AI_THREADS, batches.size()));
        List<Future<List<JsonNode>>> futures = new ArrayList<>();
        try {
            for (List<MaterialPage> batch : batches) {
                futures.add(pool.submit(() -> {
                    List<Map<String, Object>> payloadPages = new ArrayList<>();
                    for (MaterialPage page : batch) {
                        Map<String, Object> item = new HashMap<>();
                        item.put("page", page.getPageNo());
                        item.put("text", page.getContent());
                        payloadPages.add(item);
                    }
                    Map<String, Object> body = new HashMap<>();
                    body.put("materialId", materialId);
                    body.put("pages", payloadPages);
                    return aiClient.extract(userId, body).getData();
                }));
            }
        } finally {
            pool.shutdown();
        }

        int failedBatches = 0;
        for (int i = 0; i < batches.size(); i++) {
            List<JsonNode> candidates;
            try {
                candidates = futures.get(i).get();
            } catch (Exception e) {
                failedBatches++;
                LOG.warn("知识点抽取第 {} 批失败: {}", i + 1, e.getMessage());
                continue;
            }
            if (candidates == null || candidates.isEmpty()) {
                continue;
            }

            for (JsonNode node : candidates) {
                List<String> errors = JsonSchemaValidator.validate("knowledge-candidate", node);
                if (!errors.isEmpty()) {
                    LOG.warn("知识点候选不合格，跳过：{}", errors);
                    continue;
                }
                String name = node.path("name").asText("").trim();
                if (name.isEmpty()) {
                    continue;
                }
                if (isAdministrative(name)) {
                    continue;
                }
                String key = KnowledgeNameNormalizer.key(name);
                Knowledge matched = keyIndex.get(key);
                if (matched == null) {
                    for (JsonNode alias : node.path("aliases")) {
                        if (alias.isTextual()) {
                            matched = keyIndex.get(KnowledgeNameNormalizer.key(alias.asText()));
                            if (matched != null) {
                                break;
                            }
                        }
                    }
                }
                if (matched != null) {
                    // 同一个知识点再次出现：不建新记录，把证据累加上去
                    duplicates++;
                    if (clearedKnowledge.add(matched.getId())) {
                        evidenceMapper.delete(new QueryWrapper<KnowledgeEvidence>()
                                .eq("material_id", materialId)
                                .eq("knowledge_id", matched.getId()));
                    }
                    evidenceCount += saveEvidence(matched.getId(), materialId, node);
                    saveAliases(matched.getId(), node, keyIndex, matched);
                    continue;
                }

                Knowledge knowledge = buildKnowledge(userId, courseId, chapterId, materialId, node, name);
                knowledge.setNameKey(key);
                try {
                    knowledgeMapper.insert(knowledge);
                    keyIndex.put(key, knowledge);
                    saveAliases(knowledge.getId(), node, keyIndex, knowledge);
                    created++;
                    evidenceCount += saveEvidence(knowledge.getId(), materialId, node);
                } catch (org.springframework.dao.DuplicateKeyException e) {
                    // 两个章节的知识点任务是并发跑的，课程内同名知识点可能同时通过内存去重后撞唯一键。
                    // 撞键说明这个知识点已被另一章创建：改成复用已有记录、补证据，不能让整章任务失败。
                    Knowledge existing = knowledgeMapper.selectOne(new QueryWrapper<Knowledge>()
                            .eq("course_id", courseId)
                            .eq("user_id", userId)
                            .eq("name_key", key)
                            .eq("deleted", 0L)
                            .last("LIMIT 1"));
                    if (existing == null) {
                        throw e;
                    }
                    keyIndex.put(key, existing);
                    duplicates++;
                    if (clearedKnowledge.add(existing.getId())) {
                        evidenceMapper.delete(new QueryWrapper<KnowledgeEvidence>()
                                .eq("material_id", materialId)
                                .eq("knowledge_id", existing.getId()));
                    }
                    evidenceCount += saveEvidence(existing.getId(), materialId, node);
                    saveAliases(existing.getId(), node, keyIndex, existing);
                }
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("pages", usable.size());
        result.put("created", created);
        result.put("duplicates", duplicates);
        result.put("evidence", evidenceCount);
        result.put("failedBatches", failedBatches);
        return result;
    }

    private Knowledge buildKnowledge(Long userId, Long courseId, Long chapterId, Long materialId,
                                     JsonNode node, String name) {
        Knowledge knowledge = new Knowledge();
        knowledge.setUserId(userId);
        knowledge.setCourseId(courseId);
        knowledge.setChapterId(chapterId);
        knowledge.setName(name.length() > 80 ? name.substring(0, 80) : name);
        knowledge.setType(mapType(node.path("type").asText("CONCEPT")));
        knowledge.setImportance(toImportance(node.path("confidence").asDouble(0.6)));
        knowledge.setMaterialId(materialId);
        knowledge.setCreatedAt(LocalDateTime.now());
        knowledge.setDeleted(0L);

        JsonNode evidence = node.path("evidence");
        if (evidence.isArray() && !evidence.isEmpty()) {
            knowledge.setPageNo(evidence.get(0).path("page").asInt(1));
        }
        return knowledge;
    }

    /** 把候选里的别名挂到知识点上，后续同义说法就能命中 */
    private void saveAliases(Long knowledgeId, JsonNode node, Map<String, Knowledge> keyIndex, Knowledge owner) {
        for (JsonNode alias : node.path("aliases")) {
            if (!alias.isTextual()) {
                continue;
            }
            String text = alias.asText().trim();
            if (text.isEmpty()) {
                continue;
            }
            String key = KnowledgeNameNormalizer.key(text);
            if (key.isEmpty() || keyIndex.containsKey(key)) {
                continue;
            }
            KnowledgeAlias entity = new KnowledgeAlias();
            entity.setKnowledgeId(knowledgeId);
            entity.setAlias(text);
            entity.setAliasKey(key);
            entity.setCreatedAt(LocalDateTime.now());
            try {
                aliasMapper.insert(entity);
                keyIndex.put(key, owner);
            } catch (Exception e) {
                // 并发下唯一键冲突，忽略即可
                LOG.debug("别名写入失败：{}", text);
            }
        }
    }

    private int saveEvidence(Long knowledgeId, Long materialId, JsonNode node) {
        JsonNode items = node.path("evidence");
        if (!items.isArray()) {
            return 0;
        }
        int count = 0;
        for (JsonNode item : items) {
            KnowledgeEvidence evidence = new KnowledgeEvidence();
            evidence.setKnowledgeId(knowledgeId);
            evidence.setMaterialId(materialId);
            evidence.setPageNo(item.path("page").asInt(1));
            evidence.setQuote(truncate(item.path("quote").asText(""), 500));
            evidence.setSignalType(item.path("signal").asText("KEYWORD"));
            evidence.setWeight(1.0);
            evidence.setVerified(1);
            evidence.setCreatedAt(LocalDateTime.now());
            QueryWrapper<KnowledgeEvidence> exists = new QueryWrapper<>();
            exists.eq("knowledge_id", knowledgeId);
            exists.eq("page_no", evidence.getPageNo());
            exists.eq("quote", evidence.getQuote());
            if (materialId == null) {
                exists.isNull("material_id");
            } else {
                exists.eq("material_id", materialId);
            }
            if (evidenceMapper.selectCount(exists) > 0) {
                continue;
            }
            try {
                evidenceMapper.insert(evidence);
                count++;
            } catch (org.springframework.dao.DuplicateKeyException e) {
                LOG.debug("证据重复，跳过：{}", evidence.getQuote());
            }
        }
        return count;
    }

    /** 课程考核/组队/提交/考勤等行政内容不是学科知识点，直接丢弃。 */
    private boolean isAdministrative(String name) {
        return name.matches(".*(课程考核方式|成绩构成|实验任务与提交|组队要求|答辩与提交|课堂加分|考勤).*");
    }

    /** CONCEPT 保留；方法/计算/证明按 SKILL 处理，案例单独 */
    private String mapType(String type) {
        return switch (type) {
            case "CASE" -> "CASE";
            case "CONCEPT" -> "CONCEPT";
            default -> "SKILL";
        };
    }

    private int toImportance(double confidence) {
        int value = (int) Math.round(confidence * 5);
        return Math.min(5, Math.max(1, value));
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

}

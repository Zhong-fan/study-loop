package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.practice.entity.PredictionPaper;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.mapper.PredictionPaperMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.PredictItemVO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 预测套卷：生成一次保存一套，后续在套卷列表里重复打开做题。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class PredictionPaperService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final PredictService predictService;
    private final PredictionPaperMapper paperMapper;
    private final QuestionMapper questionMapper;
    private final ObjectMapper objectMapper;

    public PredictionPaperService(PredictService predictService, PredictionPaperMapper paperMapper,
                                  QuestionMapper questionMapper, ObjectMapper objectMapper) {
        this.predictService = predictService;
        this.paperMapper = paperMapper;
        this.questionMapper = questionMapper;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> create(Long userId, Long courseId, int size) {
        Map<String, Object> generated = predictService.build(userId, courseId, size);
        List<PredictItemVO> items = new ArrayList<>();
        Object raw = generated.get("items");
        if (raw instanceof List<?> list) {
            for (Object row : list) {
                if (row instanceof PredictItemVO item && item.getQuestionId() != null) {
                    items.add(item);
                }
            }
        }
        if (items.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    String.valueOf(generated.getOrDefault("message", "还没有可用的预测题")));
        }
        long count = paperMapper.selectCount(new QueryWrapper<PredictionPaper>()
                .eq("user_id", userId)
                .eq("course_id", courseId));
        PredictionPaper paper = new PredictionPaper();
        paper.setUserId(userId);
        paper.setCourseId(courseId);
        paper.setTitle("第 " + (count + 1) + " 套预测卷");
        paper.setQuestionCount(items.size());
        paper.setTeacherKnowledgeTotal(intValue(generated.get("teacherKnowledgeTotal")));
        paper.setCoveredTeacherKnowledge(intValue(generated.get("coveredTeacherKnowledge")));
        paper.setOutlineKnowledgeTotal(intValue(generated.get("outlineKnowledgeTotal")));
        paper.setCoveredOutlineKnowledge(intValue(generated.get("coveredOutlineKnowledge")));
        try {
            paper.setItemsJson(objectMapper.writeValueAsString(items));
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "预测卷保存失败");
        }
        paper.setCreatedAt(LocalDateTime.now());
        paperMapper.insert(paper);
        return summary(paper);
    }

    public List<Map<String, Object>> list(Long userId, Long courseId) {
        QueryWrapper<PredictionPaper> wrapper = new QueryWrapper<PredictionPaper>()
                .eq("user_id", userId)
                .orderByDesc("created_at")
                .orderByDesc("id");
        if (courseId != null) {
            wrapper.eq("course_id", courseId);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (PredictionPaper paper : paperMapper.selectList(wrapper)) {
            result.add(summary(paper));
        }
        return result;
    }

    public Map<String, Object> detail(Long userId, Long id) {
        PredictionPaper paper = require(userId, id);
        List<PredictItemVO> items = parseItems(paper);
        List<Long> ids = items.stream().map(PredictItemVO::getQuestionId).filter(java.util.Objects::nonNull).toList();
        Map<Long, Question> byId = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Question q : questionMapper.selectBatchIds(ids)) {
                if (q != null && !Integer.valueOf(1).equals(q.getDeleted())) {
                    byId.put(q.getId(), q);
                }
            }
        }
        List<Map<String, Object>> questions = new ArrayList<>();
        for (Long questionId : ids) {
            Question q = byId.get(questionId);
            if (q == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", q.getId());
            item.put("courseId", q.getCourseId());
            item.put("chapterId", q.getChapterId());
            item.put("knowledgeId", q.getKnowledgeId());
            item.put("type", q.getType());
            item.put("stem", q.getStem());
            item.put("options", JsonConverter.toList(q.getOptions()));
            item.put("difficulty", q.getDifficulty());
            item.put("materialId", q.getMaterialId());
            item.put("pageNo", q.getPageNo());
            item.put("quote", q.getQuote());
            questions.add(item);
        }
        if (questions.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这套预测卷里的题目已不可用");
        }
        Map<String, Object> result = summary(paper);
        result.put("questions", questions);
        List<Map<String, Object>> itemViews = new ArrayList<>();
        for (PredictItemVO item : items) {
            if (!byId.containsKey(item.getQuestionId())) {
                continue;
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("questionId", item.getQuestionId());
            view.put("weight", item.getWeight());
            view.put("reason", item.getReason());
            view.put("evidenceQuote", item.getEvidenceQuote());
            view.put("evidencePage", item.getEvidencePage());
            itemViews.add(view);
        }
        result.put("items", itemViews);
        return result;
    }

    public void delete(Long userId, Long id) {
        PredictionPaper paper = require(userId, id);
        paperMapper.deleteById(paper.getId());
    }

    private PredictionPaper require(Long userId, Long id) {
        PredictionPaper paper = paperMapper.selectById(id);
        if (paper == null || !java.util.Objects.equals(userId, paper.getUserId())) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "预测卷不存在");
        }
        return paper;
    }

    private List<PredictItemVO> parseItems(PredictionPaper paper) {
        try {
            return objectMapper.readValue(paper.getItemsJson(), new TypeReference<List<PredictItemVO>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> summary(PredictionPaper paper) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", paper.getId());
        result.put("courseId", paper.getCourseId());
        result.put("title", paper.getTitle());
        result.put("questionCount", paper.getQuestionCount());
        result.put("teacherKnowledgeTotal", intValue(paper.getTeacherKnowledgeTotal()));
        result.put("coveredTeacherKnowledge", intValue(paper.getCoveredTeacherKnowledge()));
        result.put("outlineKnowledgeTotal", intValue(paper.getOutlineKnowledgeTotal()));
        result.put("coveredOutlineKnowledge", intValue(paper.getCoveredOutlineKnowledge()));
        result.put("createdAt", paper.getCreatedAt() == null ? "" : paper.getCreatedAt().format(TIME_FORMAT));
        return result;
    }

    private int intValue(Object raw) {
        if (raw instanceof Number number) {
            return number.intValue();
        }
        if (raw == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(raw));
        } catch (Exception ignored) {
            return 0;
        }
    }
}

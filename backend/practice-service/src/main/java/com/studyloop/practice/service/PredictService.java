package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.result.Result;
import com.studyloop.contract.ExamFrequency;
import com.studyloop.practice.client.ContentExamClient;
import com.studyloop.practice.client.ContentWeightClient;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.QuestionKnowledge;
import com.studyloop.practice.mapper.QuestionKnowledgeMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.service.SourceQuestionPolicy.CourseSourceScope;
import com.studyloop.practice.vo.PredictItemVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 预测卷组卷。
 * <p>
 * 只从老师提供资料和真实考题中抽题；先逐个覆盖老师范围知识点（大纲优先），
 * 再按权重补足题量。一次卷面的覆盖数会在结果里明确返回，不足题量不倒灌来源不明的旧题。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class PredictService {

    private static final Logger LOG = LoggerFactory.getLogger(PredictService.class);

    private final ContentWeightClient contentClient;
    private final ContentExamClient examClient;
    private final QuestionKnowledgeMapper questionKnowledgeMapper;
    private final QuestionMapper questionMapper;
    private final SourceQuestionPolicy sourcePolicy;

    public PredictService(ContentWeightClient contentClient, ContentExamClient examClient,
                          QuestionKnowledgeMapper questionKnowledgeMapper, QuestionMapper questionMapper,
                          SourceQuestionPolicy sourcePolicy) {
        this.contentClient = contentClient;
        this.examClient = examClient;
        this.questionKnowledgeMapper = questionKnowledgeMapper;
        this.questionMapper = questionMapper;
        this.sourcePolicy = sourcePolicy;
    }

    public Map<String, Object> build(Long userId, Long courseId, int size) {
        int limit = Math.max(1, size);
        Map<String, Object> result = new LinkedHashMap<>();

        CourseSourceScope scope;
        try {
            scope = sourcePolicy.resolve(userId, courseId);
        } catch (Exception e) {
            LOG.warn("读取老师范围失败 courseId={}: {}", courseId, e.getMessage());
            result.put("items", List.of());
            result.put("message", "读取老师资料范围失败，请稍后重试");
            result.put("teacherKnowledgeTotal", 0);
            result.put("coveredTeacherKnowledge", 0);
            result.put("outlineKnowledgeTotal", 0);
            result.put("coveredOutlineKnowledge", 0);
            return result;
        }

        List<Map<String, Object>> weights;
        try {
            Result<List<Map<String, Object>>> response = contentClient.weighted(userId, courseId);
            weights = response == null || response.getData() == null ? List.of() : response.getData();
        } catch (Exception e) {
            LOG.warn("取知识点权重失败: {}", e.getMessage());
            weights = List.of();
        }

        // 真题里出现过的知识点，优先级再抬一点：最多 +30%
        Map<Long, ExamFrequency> examById = new HashMap<>();
        try {
            Result<List<ExamFrequency>> examResponse = examClient.weighted(userId, courseId);
            if (examResponse != null && examResponse.getData() != null) {
                for (ExamFrequency row : examResponse.getData()) {
                    if (row.knowledgeId() != null) {
                        examById.put(row.knowledgeId(), row);
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("取真题频次失败: {}", e.getMessage());
        }

        for (Map<String, Object> item : weights) {
            Object id = item.get("knowledgeId");
            if (id == null) {
                continue;
            }
            ExamFrequency exam = examById.get(longValue(id));
            int examCount = exam == null || exam.examCount() == null ? 0 : exam.examCount();
            item.put("examCount", examCount);
            if (examCount > 0) {
                double base = Double.parseDouble(String.valueOf(item.getOrDefault("weight", 0)));
                double boosted = Math.min(1.0, base * (1 + Math.min(0.3, examCount * 0.1)));
                item.put("weight", Math.round(boosted * 100) / 100.0);
            }
        }

        Map<Long, Map<String, Object>> weightById = new LinkedHashMap<>();
        for (Map<String, Object> item : weights) {
            Long id = longValue(item.get("knowledgeId"));
            if (id != null) {
                weightById.put(id, item);
            }
        }

        QueryWrapper<Question> eligibleWrapper = new QueryWrapper<Question>()
                .eq("user_id", userId)
                .eq("course_id", courseId)
                .eq("deleted", 0)
                .eq("review_status", "ACCEPTED");
        sourcePolicy.applyEligibility(eligibleWrapper, scope);
        List<Question> eligibleQuestions = questionMapper.selectList(eligibleWrapper);

        Set<Long> allTeacherKnowledge = new LinkedHashSet<>(scope.teacherKnowledgeIds());
        Set<Long> outlineKnowledge = new LinkedHashSet<>(scope.outlineKnowledgeIds());
        Set<Long> assignmentKnowledge = new LinkedHashSet<>(scope.assignmentKnowledgeIds());

        if (eligibleQuestions.isEmpty()) {
            return emptyResult(result, allTeacherKnowledge.size(), outlineKnowledge.size(),
                    allTeacherKnowledge.isEmpty()
                            ? "这门课还没有老师提供或真实考题来源的可用题目"
                            : "老师范围知识点还没有可用的已接受题目，请先完成出题");
        }

        Map<Long, List<Long>> questionToKnowledge = loadQuestionKnowledge(eligibleQuestions);
        Map<Long, Double> questionWeight = new HashMap<>();
        Map<Long, Question> questionById = new LinkedHashMap<>();
        for (Question question : eligibleQuestions) {
            questionById.put(question.getId(), question);
            double max = 0;
            for (Long knowledgeId : questionToKnowledge.getOrDefault(question.getId(), List.of())) {
                Map<String, Object> weight = weightById.get(knowledgeId);
                if (weight != null) {
                    max = Math.max(max, doubleValue(weight.get("weight")));
                }
            }
            questionWeight.put(question.getId(), max);
        }

        List<Long> teacherOrder = new ArrayList<>(allTeacherKnowledge);
        teacherOrder.sort((a, b) -> {
            int rankCompare = Integer.compare(teacherRank(a, outlineKnowledge, assignmentKnowledge),
                    teacherRank(b, outlineKnowledge, assignmentKnowledge));
            if (rankCompare != 0) {
                return rankCompare;
            }
            int weightCompare = Double.compare(questionKnowledgeWeight(weightById, b), questionKnowledgeWeight(weightById, a));
            if (weightCompare != 0) {
                return weightCompare;
            }
            return Long.compare(a, b);
        });

        Map<Long, List<Long>> candidatesByKnowledge = new HashMap<>();
        for (Question question : eligibleQuestions) {
            for (Long knowledgeId : questionToKnowledge.getOrDefault(question.getId(), List.of())) {
                if (allTeacherKnowledge.contains(knowledgeId)) {
                    candidatesByKnowledge.computeIfAbsent(knowledgeId, key -> new ArrayList<>()).add(question.getId());
                }
            }
        }

        List<PredictItemVO> items = new ArrayList<>();
        Set<Long> usedQuestions = new LinkedHashSet<>();
        Set<Long> coveredTeacher = new LinkedHashSet<>();
        List<Long> missingTeacher = new ArrayList<>();

        // 第一步：按老师范围优先级逐点取一题；同一题如果覆盖多个知识点，一并记为已覆盖。
        for (Long knowledgeId : teacherOrder) {
            if (items.size() >= limit) {
                break;
            }
            if (coveredTeacher.contains(knowledgeId)) {
                continue;
            }
            Question picked = pickCoverageQuestion(candidatesByKnowledge.getOrDefault(knowledgeId, List.of()),
                    usedQuestions, coveredTeacher, allTeacherKnowledge, questionById, questionWeight,
                    questionToKnowledge);
            if (picked == null) {
                missingTeacher.add(knowledgeId);
                continue;
            }
            List<Long> linked = questionToKnowledge.getOrDefault(picked.getId(), List.of());
            usedQuestions.add(picked.getId());
            for (Long linkedKnowledge : linked) {
                if (allTeacherKnowledge.contains(linkedKnowledge)) {
                    coveredTeacher.add(linkedKnowledge);
                }
            }
            items.add(toItem(picked, linked, weightById, questionWeight, allTeacherKnowledge,
                    outlineKnowledge, scope, "coverage"));
        }

        // 第二步：按权重补题。题量不足时只能少出，绝不放回未确认来源的旧题。
        List<Question> remaining = eligibleQuestions.stream()
                .filter(question -> !usedQuestions.contains(question.getId()))
                .sorted((a, b) -> {
                    int compared = Double.compare(questionWeight.getOrDefault(b.getId(), 0.0),
                            questionWeight.getOrDefault(a.getId(), 0.0));
                    return compared != 0 ? compared : Long.compare(a.getId(), b.getId());
                })
                .toList();
        for (Question question : remaining) {
            if (items.size() >= limit) {
                break;
            }
            List<Long> linked = questionToKnowledge.getOrDefault(question.getId(), List.of());
            usedQuestions.add(question.getId());
            for (Long linkedKnowledge : linked) {
                if (allTeacherKnowledge.contains(linkedKnowledge)) {
                    coveredTeacher.add(linkedKnowledge);
                }
            }
            items.add(toItem(question, linked, weightById, questionWeight, allTeacherKnowledge,
                    outlineKnowledge, scope, "fill"));
        }

        result.put("items", items);
        result.put("total", items.size());
        result.put("teacherKnowledgeTotal", allTeacherKnowledge.size());
        result.put("coveredTeacherKnowledge", coveredTeacher.size());
        result.put("outlineKnowledgeTotal", outlineKnowledge.size());
        int coveredOutline = (int) coveredTeacher.stream().filter(outlineKnowledge::contains).count();
        result.put("coveredOutlineKnowledge", coveredOutline);
        result.put("missingTeacherKnowledgeCount", missingTeacher.size());
        if (items.isEmpty()) {
            result.put("message", "没有可生成的预测题");
        } else if (!missingTeacher.isEmpty()) {
            result.put("message", "有 " + missingTeacher.size() + " 个老师范围知识点当前没有可用题目");
        } else if (items.size() < limit) {
            result.put("message", "可用题目只有 " + items.size() + " 道，已全部生成");
        } else if (coveredTeacher.size() < allTeacherKnowledge.size()) {
            result.put("message", "本次题量覆盖老师范围知识点 " + coveredTeacher.size()
                    + " / " + allTeacherKnowledge.size() + "，增大题量可继续覆盖");
        }
        return result;
    }

    private Map<String, Object> emptyResult(Map<String, Object> result, int teacherTotal,
                                            int outlineTotal, String message) {
        result.put("items", List.of());
        result.put("total", 0);
        result.put("teacherKnowledgeTotal", teacherTotal);
        result.put("coveredTeacherKnowledge", 0);
        result.put("outlineKnowledgeTotal", outlineTotal);
        result.put("coveredOutlineKnowledge", 0);
        result.put("missingTeacherKnowledgeCount", teacherTotal);
        result.put("message", message);
        return result;
    }

    private Map<Long, List<Long>> loadQuestionKnowledge(List<Question> questions) {
        List<Long> ids = questions.stream().map(Question::getId).toList();
        Map<Long, LinkedHashSet<Long>> merged = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            List<QuestionKnowledge> links = questionKnowledgeMapper.selectList(
                    new QueryWrapper<QuestionKnowledge>().in("question_id", ids));
            for (QuestionKnowledge link : links) {
                if (link.getQuestionId() != null && link.getKnowledgeId() != null) {
                    merged.computeIfAbsent(link.getQuestionId(), key -> new LinkedHashSet<>())
                            .add(link.getKnowledgeId());
                }
            }
        }
        for (Question question : questions) {
            if (question.getKnowledgeId() != null) {
                merged.computeIfAbsent(question.getId(), key -> new LinkedHashSet<>())
                        .add(question.getKnowledgeId());
            }
        }
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (Map.Entry<Long, LinkedHashSet<Long>> entry : merged.entrySet()) {
            result.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return result;
    }

    private Question pickCoverageQuestion(List<Long> candidates, Set<Long> used,
                                          Set<Long> coveredTeacher, Set<Long> teacherKnowledge,
                                          Map<Long, Question> questionById,
                                          Map<Long, Double> questionWeight,
                                          Map<Long, List<Long>> questionToKnowledge) {
        Question best = null;
        double bestWeight = -1;
        int bestExtra = -1;
        for (Long id : candidates) {
            if (used.contains(id)) {
                continue;
            }
            Question question = questionById.get(id);
            if (question == null) {
                continue;
            }
            double weight = questionWeight.getOrDefault(id, 0.0);
            // 覆盖尚未覆盖的老师知识点越多，越优先；同分再按权重和题号稳定排序。
            int extra = 0;
            for (Long knowledgeId : questionToKnowledge.getOrDefault(id, List.of())) {
                if (teacherKnowledge.contains(knowledgeId) && !coveredTeacher.contains(knowledgeId)) {
                    extra++;
                }
            }
            if (best == null || weight > bestWeight + 1e-9
                    || (Math.abs(weight - bestWeight) <= 1e-9 && extra > bestExtra)
                    || (Math.abs(weight - bestWeight) <= 1e-9 && extra == bestExtra && id < best.getId())) {
                best = question;
                bestWeight = weight;
                bestExtra = extra;
            }
        }
        return best;
    }

    private PredictItemVO toItem(Question question, List<Long> linkedKnowledge,
                                 Map<Long, Map<String, Object>> weightById,
                                 Map<Long, Double> questionWeight,
                                 Set<Long> teacherKnowledge, Set<Long> outlineKnowledge,
                                 CourseSourceScope scope, String phase) {
        PredictItemVO item = new PredictItemVO();
        item.setQuestionId(question.getId());
        item.setType(question.getType());
        item.setStem(question.getStem());
        item.setKnowledgeIds(linkedKnowledge);
        item.setWeight(questionWeight.getOrDefault(question.getId(), 0.0));

        Map<String, Object> best = bestKnowledge(linkedKnowledge, weightById, teacherKnowledge);
        String reason = reasonOf(best);
        boolean outlineLinked = linkedKnowledge.stream().anyMatch(outlineKnowledge::contains);
        boolean teacherLinked = linkedKnowledge.stream().anyMatch(teacherKnowledge::contains);
        boolean teacherMaterial = question.getMaterialId() != null
                && scope.teacherMaterialIds().contains(question.getMaterialId());
        String prefix = outlineLinked ? "大纲范围：" : teacherLinked ? "老师范围："
                : teacherMaterial ? "老师资料："
                : question.getSourceExamItemId() != null ? "真实考题来源：" : "";
        if (reason.isBlank() && !prefix.isBlank()) {
            reason = "已核对来源资料";
        }
        item.setReason(prefix + reason);
        Object quote = best.get("topQuote");
        item.setEvidenceQuote(quote == null ? null : String.valueOf(quote));
        Object topPage = best.get("topPage");
        item.setEvidencePage(topPage == null ? null : Integer.valueOf(String.valueOf(topPage)));
        return item;
    }

    private Map<String, Object> bestKnowledge(List<Long> linkedKnowledge,
                                              Map<Long, Map<String, Object>> weightById,
                                              Set<Long> teacherKnowledge) {
        if (linkedKnowledge.isEmpty()) {
            return Map.of();
        }
        List<Long> teacherLinked = linkedKnowledge.stream().filter(teacherKnowledge::contains).toList();
        List<Long> pool = teacherLinked.isEmpty() ? linkedKnowledge : teacherLinked;
        Long best = pool.stream()
                .max(Comparator.comparingDouble((Long id) -> questionKnowledgeWeight(weightById, id))
                        .thenComparingLong(id -> -id))
                .orElse(pool.get(0));
        return weightById.getOrDefault(best, Map.of());
    }

    private double questionKnowledgeWeight(Map<Long, Map<String, Object>> weightById, Long knowledgeId) {
        Map<String, Object> weight = weightById.get(knowledgeId);
        return weight == null ? 0 : doubleValue(weight.get("weight"));
    }

    private int teacherRank(Long knowledgeId, Set<Long> outline, Set<Long> assignment) {
        if (outline.contains(knowledgeId)) {
            return 0;
        }
        if (assignment.contains(knowledgeId)) {
            return 1;
        }
        return 2;
    }

    private Long longValue(Object raw) {
        if (raw instanceof Number number) {
            return number.longValue();
        }
        if (raw == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(raw).trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private double doubleValue(Object raw) {
        if (raw instanceof Number number) {
            return number.doubleValue();
        }
        if (raw == null) {
            return 0;
        }
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private String reasonOf(Map<String, Object> weight) {
        if (weight.isEmpty()) {
            return "";
        }
        String name = String.valueOf(weight.getOrDefault("name", "这个知识点"));
        Object page = weight.get("topPage");
        String where = page == null ? "" : "，出自第 " + page + " 页";

        int keywords = intValue(weight.get("keywordCount"));
        int examples = intValue(weight.get("exampleCount"));
        String why;
        if (keywords > 0 && examples > 0) {
            why = "老师标了重点，资料里也有例题";
        } else if (keywords > 0) {
            why = "老师标了重点";
        } else if (examples > 0) {
            why = "资料里有例题";
        } else {
            why = "资料里讲到过";
        }
        int examCount = intValue(weight.get("examCount"));
        String examHint = examCount > 0 ? "，真题里出现过 " + examCount + " 次" : "";
        return "「" + name + "」" + why + where + examHint;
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

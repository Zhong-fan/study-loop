package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.contract.ExamPaperItem;
import com.studyloop.practice.client.ContentExamPaperClient;
import com.studyloop.practice.dto.QuizCreateRequest;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.mapper.QuestionMapper;

import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.ExamPaperStartVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 真题客观题转成标准 question，再复用 quiz 判分/错题链路。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class ExamPaperService {
    private static final Set<String> AUTO_GRADABLE = Set.of("SINGLE", "MULTIPLE", "JUDGE", "BLANK");
    private final ContentExamPaperClient examClient;
    private final QuestionMapper questionMapper;
    private final QuizService quizService;
    private final ReviewService reviewService;

    public ExamPaperService(ContentExamPaperClient examClient, QuestionMapper questionMapper,
                            QuizService quizService, ReviewService reviewService) {
        this.examClient = examClient;
        this.questionMapper = questionMapper;
        this.quizService = quizService;
        this.reviewService = reviewService;
    }

    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public ExamPaperStartVO startPaper(Long userId, Long examId, Long courseId, String title) {
        List<ExamPaperItem> items = examClient.items(userId, examId).getData();
        if (items == null || items.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这份真题还没有题目");
        }
        int objective = 0;
        int subjective = 0;
        for (ExamPaperItem item : items) {
            if (autoGradable(item)) objective++;
            else subjective++;
        }
        ExamPaperStartVO vo = new ExamPaperStartVO();
        vo.setExamId(examId);
        vo.setCourseId(courseId);
        vo.setObjectiveCount(objective);
        vo.setSelfReviewCount(subjective);
        if (objective > 0) {
            vo.setMode("QUIZ");
            vo.setQuizId(createQuiz(userId, examId, courseId, title));
            vo.setMessage("客观题已生成可交卷整卷");
        } else {
            vo.setMode("SELF_REVIEW");
            vo.setMessage("这份真题为简答题，进入整卷自评");
        }
        return vo;
    }

    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public Long createQuiz(Long userId, Long examId, Long courseId, String title) {
        List<ExamPaperItem> items = examClient.items(userId, examId).getData();
        if (items == null || items.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这份真题还没有题目");
        }
        List<Long> questionIds = new ArrayList<>();
        for (ExamPaperItem item : items) {
            if (!autoGradable(item)) {
                continue;
            }
            String type = item.type().toUpperCase();
            Question existing = questionMapper.selectOne(new QueryWrapper<Question>()
                    .eq("user_id", userId)
                    .eq("source_exam_item_id", item.id())
                    .last("LIMIT 1"));
            if (existing == null) {
                Question q = new Question();
                q.setUserId(userId);
                q.setCourseId(courseId);
                q.setSourceExamItemId(item.id());
                q.setType(type);
                q.setStem(item.stem());
                q.setOptions(JsonConverter.toJson(item.options() == null ? List.of() : item.options()));
                q.setAnswer(JsonConverter.toJson(normalizeAnswer(type, item.answer(), item.options())));
                q.setAnalysis(item.analysis() == null || item.analysis().isBlank()
                        ? "来自真题整卷" : item.analysis());
                q.setDifficulty(3);
                q.setReviewStatus("ACCEPTED");
                q.setStatus(0);
                q.setCreatedAt(LocalDateTime.now());
                q.setUpdatedAt(LocalDateTime.now());
                q.setDeleted(0);
                questionMapper.insert(q);
                existing = q;
            }
            questionIds.add(existing.getId());
        }
        if (questionIds.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    "这份真题没有可自动判分的客观题（选择题需保留选项，简答题请用自评）");
        }
        QuizCreateRequest request = new QuizCreateRequest();
        request.setCourseId(courseId);
        request.setTitle(title == null || title.isBlank() ? "真题整卷" : title);
        request.setQuestionIds(questionIds);
        return quizService.create(request);
    }

    /** 简答题自评：写 attempt + 掌握度，进错题本。 */
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public int selfReview(Long userId, Long examId, Long courseId, java.util.Map<Long, Integer> ratings,
                          java.util.Map<Long, String> answers) {
        if (ratings == null || ratings.isEmpty()) return 0;
        List<ExamPaperItem> items = examClient.items(userId, examId).getData();
        if (items == null) return 0;
        int saved = 0;
        for (ExamPaperItem item : items) {
            Integer rating = ratings.get(item.id());
            if (rating == null) continue;
            Question q = questionMapper.selectOne(new QueryWrapper<Question>()
                    .eq("user_id", userId).eq("source_exam_item_id", item.id()).last("LIMIT 1"));
            if (q == null) {
                q = new Question();
                q.setUserId(userId); q.setCourseId(courseId);
                q.setSourceExamItemId(item.id());
                q.setType("SUBJECTIVE");
                q.setStem(item.stem());
                q.setOptions("[]");
                q.setAnswer(JsonConverter.toJson(List.of(item.answer() == null ? "" : item.answer())));
                q.setAnalysis(item.analysis() == null || item.analysis().isBlank()
                        ? "来自真题整卷" : item.analysis());
                q.setDifficulty(3); q.setReviewStatus("ACCEPTED"); q.setStatus(0);
                q.setCreatedAt(LocalDateTime.now()); q.setUpdatedAt(LocalDateTime.now()); q.setDeleted(0);
                questionMapper.insert(q);
            }
            String answer = answers == null ? null : answers.get(item.id());
            reviewService.rateQuestion(q.getId(), rating, 0L, answer == null || answer.isBlank()
                    ? null : JsonConverter.toJson(List.of(answer)));
            saved++;
        }
        return saved;
    }

    private boolean autoGradable(ExamPaperItem item) {
        String type = item.type() == null ? "" : item.type().toUpperCase();
        if (!AUTO_GRADABLE.contains(type)) {
            return false;
        }
        if ("SINGLE".equals(type) || "MULTIPLE".equals(type)) {
            return item.options() != null && !item.options().isEmpty();
        }
        return true;
    }

    /** 把真题原答案转换成题库使用的答案格式：选择/判断用选项字母，填空保留原文。 */
    private List<String> normalizeAnswer(String type, String rawAnswer, List<String> options) {
        String answer = rawAnswer == null ? "" : rawAnswer.trim();
        if (answer.isEmpty()) {
            return List.of();
        }
        List<String> opts = options == null ? List.of() : options;
        if ("SINGLE".equals(type) || "JUDGE".equals(type)) {
            String letter = letterFor(answer, opts);
            return List.of(letter);
        }
        if ("MULTIPLE".equals(type)) {
            List<String> letters = new ArrayList<>();
            // 连续字母（ABD）和带分隔符（A,B,D / A B D）都是常见原卷答案写法。
            if (answer.matches("(?i)[A-Z]+")) {
                for (char c : answer.toUpperCase().toCharArray()) {
                    String letter = String.valueOf(c);
                    if (!letters.contains(letter)) {
                        letters.add(letter);
                    }
                }
            } else {
                for (String item : answer.split("[\\s,，、;；]+")) {
                    if (item.isBlank()) continue;
                    String letter = letterFor(item, opts);
                    if (!letter.isBlank() && !letters.contains(letter)) {
                        letters.add(letter);
                    }
                }
            }
            return letters;
        }
        return List.of(answer);
    }

    private String letterFor(String answer, List<String> options) {
        String value = answer.trim();
        // 答案直接是选项内容（如“正确/错误”）时，映射回该选项的字母。
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i) != null && options.get(i).trim().equalsIgnoreCase(value)) {
                return String.valueOf((char) ('A' + i));
            }
        }
        String upper = value.toUpperCase();
        if (upper.matches("[A-Z]")) {
            return upper;
        }
        if ("正确".equals(value) || "对".equals(value) || "TRUE".equalsIgnoreCase(value)) {
            return "A";
        }
        if ("错误".equals(value) || "错".equals(value) || "FALSE".equalsIgnoreCase(value)) {
            return "B";
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[A-Za-z]").matcher(value);
        return matcher.find() ? matcher.group().toUpperCase() : value;
    }
}

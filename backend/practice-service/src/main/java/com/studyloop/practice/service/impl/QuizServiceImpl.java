package com.studyloop.practice.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.practice.dto.QuizCreateRequest;
import com.studyloop.practice.dto.QuizSubmitRequest;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.Quiz;
import com.studyloop.practice.entity.QuizAnswer;
import com.studyloop.practice.entity.QuizItem;
import com.studyloop.practice.judge.AnswerJudge;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.mapper.QuizAnswerMapper;
import com.studyloop.practice.mapper.QuizItemMapper;
import com.studyloop.practice.mapper.QuizMapper;
import com.studyloop.practice.service.QuizService;
import com.studyloop.practice.service.ReviewService;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.QuizDetailVO;
import com.studyloop.practice.vo.QuizQuestionVO;
import com.studyloop.practice.vo.QuizResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.LinkedHashMap;

/**
 * 组卷与交卷判分。
 * <p>
 * 两个要点：
 * 1. 只抽客观题 —— 主观题不能自动判分，混进来就没有"交卷即出分"。
 * 2. 判完分把结果回流到复习卡，让这次自测影响下次复习时间。
 */
@Slf4j
@Service
public class QuizServiceImpl implements QuizService {

    /** 能参与组卷的题型 */
    private static final List<String> OBJECTIVE_TYPES = Arrays.asList(
            "SINGLE", "MULTIPLE", "JUDGE", "BLANK"
    );

    private final QuizMapper quizMapper;
    private final QuizItemMapper quizItemMapper;
    private final QuizAnswerMapper quizAnswerMapper;
    private final QuestionMapper questionMapper;
    private final ReviewService reviewService;
    private final ObjectMapper objectMapper;
    private final ContentKnowledgeClient contentKnowledgeClient;
    private final PlatformTransactionManager transactionManager;

    public QuizServiceImpl(QuizMapper quizMapper,
                           QuizItemMapper quizItemMapper,
                           QuizAnswerMapper quizAnswerMapper,
                           QuestionMapper questionMapper,
                           ReviewService reviewService, ObjectMapper objectMapper,
                           ContentKnowledgeClient contentKnowledgeClient,
                           PlatformTransactionManager transactionManager) {
        this.quizMapper = quizMapper;
        this.quizItemMapper = quizItemMapper;
        this.quizAnswerMapper = quizAnswerMapper;
        this.questionMapper = questionMapper;
        this.reviewService = reviewService;
        this.objectMapper = objectMapper;
        this.contentKnowledgeClient = contentKnowledgeClient;
        this.transactionManager = transactionManager;
    }

    @Override
    @Transactional
    public Long create(QuizCreateRequest request) {
        Long userId = UserContext.requireUserId();
        if (request.getBlueprint() != null
                && request.getBlueprint().getItems() != null
                && !request.getBlueprint().getItems().isEmpty()) {
            return createFromBlueprint(userId, request);
        }

        int count = request.getCount() == null ? 10 : request.getCount();
        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("deleted", 0);
        wrapper.eq("course_id", request.getCourseId());
        wrapper.eq("review_status", "ACCEPTED");
        wrapper.in("type", OBJECTIVE_TYPES);
        wrapper.last("ORDER BY RAND() LIMIT " + count);

        List<Question> questions = questionMapper.selectList(wrapper);
        if (questions.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这门课还没有可以组卷的客观题");
        }

        Quiz quiz = new Quiz();
        quiz.setUserId(userId);
        quiz.setCourseId(request.getCourseId());
        quiz.setTitle(request.getTitle() == null || request.getTitle().isBlank()
                ? "自测 " + LocalDateTime.now().toLocalDate()
                : request.getTitle().trim());
        quiz.setQuestionCount(questions.size());
        quiz.setTotalScore((double) questions.size());
        quiz.setStatus(0);
        quiz.setCreatedAt(LocalDateTime.now());
        quizMapper.insert(quiz);

        int sort = 1;
        for (Question question : questions) {
            QuizItem item = new QuizItem();
            item.setQuizId(quiz.getId());
            item.setQuestionId(question.getId());
            item.setSort(sort++);
            item.setScore(1.0);
            quizItemMapper.insert(item);
        }
        return quiz.getId();
    }

    /** 按蓝图组卷：每种题型按数量抽题，按设定分值计分 */
    private Long createFromBlueprint(Long userId, QuizCreateRequest request) {
        Set<Long> used = new LinkedHashSet<>();
        List<QuizItem> items = new ArrayList<>();
        double totalScore = 0;
        int sort = 1;

        for (QuizCreateRequest.Item spec : request.getBlueprint().getItems()) {
            String type = spec.getType() == null ? "" : spec.getType().toUpperCase();
            if (!OBJECTIVE_TYPES.contains(type)) {
                continue;
            }
            int need = spec.getCount() == null ? 1 : Math.max(1, Math.min(spec.getCount(), 50));
            double score = spec.getScore() == null ? 1 : Math.max(0.5, spec.getScore());

            QueryWrapper<Question> wrapper = new QueryWrapper<>();
            wrapper.eq("user_id", userId);
            wrapper.eq("deleted", 0);
            wrapper.eq("course_id", request.getCourseId());
            wrapper.eq("review_status", "ACCEPTED");
            wrapper.eq("type", type);
            if (!used.isEmpty()) {
                wrapper.notIn("id", used);
            }
            wrapper.last("ORDER BY RAND() LIMIT " + need);
            for (Question question : questionMapper.selectList(wrapper)) {
                if (!used.add(question.getId())) {
                    continue;
                }
                QuizItem item = new QuizItem();
                item.setQuestionId(question.getId());
                item.setSort(sort++);
                item.setScore(score);
                items.add(item);
                totalScore += score;
            }
        }

        if (items.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "题库里没有蓝图要求的题型，先生成一些客观题");
        }

        Quiz quiz = new Quiz();
        quiz.setUserId(userId);
        quiz.setCourseId(request.getCourseId());
        quiz.setTitle(request.getTitle() == null || request.getTitle().isBlank()
                ? "模拟卷 " + LocalDateTime.now().toLocalDate()
                : request.getTitle().trim());
        quiz.setQuestionCount(items.size());
        quiz.setTotalScore(totalScore);
        quiz.setDurationMinutes(request.getBlueprint().getDurationMinutes());
        try {
            quiz.setBlueprintJson(objectMapper.writeValueAsString(request.getBlueprint()));
        } catch (Exception ignored) {
            // 蓝图快照只是审计信息，写不进去不影响组卷
        }
        quiz.setStatus(0);
        quiz.setCreatedAt(LocalDateTime.now());
        quizMapper.insert(quiz);

        for (QuizItem item : items) {
            item.setQuizId(quiz.getId());
            quizItemMapper.insert(item);
        }
        return quiz.getId();
    }

    @Override
    public QuizDetailVO detail(Long quizId) {
        Quiz quiz = findOwnedQuiz(quizId);
        List<QuizItem> items = listItems(quizId);

        List<Long> ids = new ArrayList<>();
        for (QuizItem item : items) {
            ids.add(item.getQuestionId());
        }
        Map<Long, Question> questionMap = loadQuestions(ids);

        QuizDetailVO vo = new QuizDetailVO();
        vo.setId(quiz.getId());
        vo.setTitle(quiz.getTitle());
        vo.setStatus(quiz.getStatus());
        vo.setTotalScore(quiz.getTotalScore());
        vo.setDurationMinutes(quiz.getDurationMinutes());

        List<QuizQuestionVO> questions = new ArrayList<>();
        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) {
                continue;
            }
            QuizQuestionVO q = new QuizQuestionVO();
            q.setQuestionId(question.getId());
            q.setType(question.getType());
            q.setStem(question.getStem());
            q.setOptions(JsonConverter.toList(question.getOptions()));
            q.setDifficulty(question.getDifficulty());
            q.setSort(item.getSort());
            q.setScore(item.getScore());
            questions.add(q);
        }
        vo.setQuestions(questions);

        Map<String, Integer> typeDist = new LinkedHashMap<>();
        Map<Integer, Integer> difficultyDist = new TreeMap<>();
        Set<Long> knowledgeIds = new LinkedHashSet<>();
        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) {
                continue;
            }
            typeDist.merge(question.getType(), 1, Integer::sum);
            if (question.getDifficulty() != null) {
                difficultyDist.merge(question.getDifficulty(), 1, Integer::sum);
            }
            if (question.getKnowledgeId() != null) {
                knowledgeIds.add(question.getKnowledgeId());
            }
        }
        vo.setTypeDistribution(typeDist);
        vo.setDifficultyDistribution(difficultyDist);
        vo.setCoveredKnowledgeCount(knowledgeIds.size());

        try {
            List<Map<String, Object>> all = contentKnowledgeClient
                    .byCourse(UserContext.requireUserId(), quiz.getCourseId()).getData();
            int totalKnowledge = all == null ? 0 : all.size();
            vo.setKnowledgeCount(totalKnowledge);
            vo.setCoverage(totalKnowledge == 0 ? 0.0
                    : Math.round(knowledgeIds.size() * 1000.0 / totalKnowledge) / 10.0);
        } catch (Exception e) {
            vo.setKnowledgeCount(0);
            vo.setCoverage(0.0);
        }

        if (quiz.getBlueprintJson() != null && !quiz.getBlueprintJson().isBlank()) {
            try {
                var bp = objectMapper.readTree(quiz.getBlueprintJson());
                vo.setRequestedTotalScore(bp.path("totalScore").asDouble(0));
                int requested = 0;
                for (var item : bp.path("items")) {
                    requested += item.path("count").asInt(0);
                }
                vo.setRequestedQuestionCount(requested);
            } catch (Exception ignored) {
                // 蓝图快照坏了不影响看卷子
            }
        }
        return vo;
    }

    @Override
    @Transactional
    public QuizResultVO submit(Long quizId, QuizSubmitRequest request) {
        Quiz quiz = findOwnedQuiz(quizId);
        if (quiz.getStatus() == 1) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这份卷子已经交过了");
        }

        List<QuizItem> items = listItems(quizId);
        Map<Long, Question> questionMap = loadQuestions(collectIds(items));

        Map<Long, List<String>> submitted = new HashMap<>();
        if (request.getAnswers() != null) {
            for (QuizSubmitRequest.Item item : request.getAnswers()) {
                submitted.put(item.getQuestionId(), item.getAnswer());
            }
        }

        double earned = 0;
        double possible = 0;
        int correctCount = 0;
        List<QuizResultVO.Item> resultItems = new ArrayList<>();
        // 复习回流放到事务提交后，避免 20 题在同一个事务里做 20 次远程调用
        List<long[]> reviewAfterCommit = new ArrayList<>();

        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) {
                continue;
            }

            List<String> correct = JsonConverter.toList(question.getAnswer());
            List<String> yours = submitted.getOrDefault(item.getQuestionId(), new ArrayList<>());
            double score = yours.isEmpty() ? 0 : AnswerJudge.judge(question.getType(), correct, yours);

            double itemScore = item.getScore() == null ? 1 : item.getScore();
            possible += itemScore;
            earned += score * itemScore;
            if (score >= 1.0) {
                correctCount++;
            }

            QuizAnswer answer = new QuizAnswer();
            answer.setQuizId(quizId);
            answer.setQuestionId(question.getId());
            answer.setUserAnswer(JsonConverter.toJson(yours));
            answer.setScore(score);
            answer.setCorrect(score >= 1.0 ? 1 : 0);
            answer.setCreatedAt(LocalDateTime.now());
            quizAnswerMapper.insert(answer);

            // 先记下，等答案和 quiz 状态提交后再回流
            reviewAfterCommit.add(new long[]{question.getId(), Math.round(score * 100)});

            QuizResultVO.Item resultItem = new QuizResultVO.Item();
            resultItem.setQuestionId(question.getId());
            resultItem.setType(question.getType());
            resultItem.setStem(question.getStem());
            resultItem.setYourAnswer(yours);
            resultItem.setCorrectAnswer(correct);
            resultItem.setScore(score);
            resultItem.setAnalysis(question.getAnalysis());
            resultItems.add(resultItem);
        }

        double total = possible <= 0 ? 0 : earned / possible * 100;
        double finalScore = Math.round(total * 10) / 10.0;
        LocalDateTime submittedAt = LocalDateTime.now();
        // 条件更新是并发交卷的唯一闸门：谁把 status 从 0 改成 1，谁才是赢家
        int changed = quizMapper.update(null, new LambdaUpdateWrapper<Quiz>()
                .eq(Quiz::getId, quizId)
                .eq(Quiz::getStatus, 0)
                .set(Quiz::getStatus, 1)
                .set(Quiz::getScore, finalScore)
                .set(Quiz::getSubmittedAt, submittedAt));
        if (changed == 0) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "这份卷子已经交过了");
        }
        quiz.setStatus(1);
        quiz.setScore(finalScore);
        quiz.setSubmittedAt(submittedAt);

        applyReviewsAfterCommit(reviewAfterCommit);

        QuizResultVO vo = new QuizResultVO();
        vo.setQuizId(quizId);
        vo.setScore(quiz.getScore());
        vo.setEarnedScore(Math.round(earned * 10) / 10.0);
        vo.setTotalScore(Math.round(possible * 10) / 10.0);
        vo.setTotal(items.size());
        vo.setCorrectCount(correctCount);
        vo.setItems(resultItems);
        return vo;
    }

    private void applyReviewsAfterCommit(List<long[]> reviews) {
        Runnable apply = () -> {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            // afterCommit 时旧事务已提交但资源仍可能绑定；必须显式开新事务
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            template.executeWithoutResult(status -> {
                for (long[] review : reviews) {
                    applyToKnowledge(review[0], review[1] / 100.0);
                }
            });
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        apply.run();
                    } catch (Exception e) {
                        log.warn("交卷后复习回流失败，答案已提交，不影响交卷结果", e);
                    }
                }
            });
        } else {
            apply.run();
        }
    }

    /** 把一道题的得分换算成复习评分，交给复习服务统一排期 */
    private void applyToKnowledge(Long questionId, double score) {
        int rating = score >= 1.0 ? 2 : (score > 0 ? 1 : 0);
        try {
            reviewService.rateQuestion(questionId, rating, 0L);
        } catch (Exception e) {
            // 单题排期失败不该让整份卷子交不上
            log.warn("自测回流掌握度失败，questionId={}", questionId, e);
        }
    }

    private Quiz findOwnedQuiz(Long quizId) {
        Long userId = UserContext.requireUserId();

        Quiz quiz = quizMapper.selectById(quizId);
        if (quiz == null || !userId.equals(quiz.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "试卷不存在");
        }
        return quiz;
    }

    private List<QuizItem> listItems(Long quizId) {
        QueryWrapper<QuizItem> wrapper = new QueryWrapper<>();
        wrapper.eq("quiz_id", quizId);
        wrapper.orderByAsc("sort");
        return quizItemMapper.selectList(wrapper);
    }

    private List<Long> collectIds(List<QuizItem> items) {
        List<Long> ids = new ArrayList<>();
        for (QuizItem item : items) {
            ids.add(item.getQuestionId());
        }
        return ids;
    }

    private Map<Long, Question> loadQuestions(List<Long> ids) {
        Map<Long, Question> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        // 一次查完，不在循环里查库
        for (Question question : questionMapper.selectBatchIds(ids)) {
            map.put(question.getId(), question);
        }
        return map;
    }
}

package com.studyloop.practice.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.practice.dto.QuizCreateRequest;
import com.studyloop.practice.dto.QuizSubmitRequest;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.QuestionKnowledge;
import com.studyloop.practice.entity.Quiz;
import com.studyloop.practice.entity.QuizAnswer;
import com.studyloop.practice.entity.QuizItem;
import com.studyloop.practice.judge.AnswerJudge;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.mapper.QuestionKnowledgeMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.mapper.QuizAnswerMapper;
import com.studyloop.practice.mapper.QuizItemMapper;
import com.studyloop.practice.mapper.QuizMapper;
import com.studyloop.practice.service.QuizReviewOutboxService;
import com.studyloop.practice.service.QuizService;
import com.studyloop.practice.service.SourceQuestionPolicy;
import com.studyloop.practice.service.SourceQuestionPolicy.CourseSourceScope;
import com.studyloop.practice.service.ReviewService;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.QuizDetailVO;
import com.studyloop.practice.vo.QuizQuestionVO;
import com.studyloop.practice.vo.QuizResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
// [注解] @Slf4j：Lombok 注入 SLF4J logger：日志进入 Spring Boot 的日志体系，便于跨服务排查；不要用 System.out 或 printStackTrace 直接输出。
@Slf4j
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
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
    private final QuestionKnowledgeMapper questionKnowledgeMapper;
    private final ReviewService reviewService;
    private final ObjectMapper objectMapper;
    private final ContentKnowledgeClient contentKnowledgeClient;
    private final QuizReviewOutboxService outboxService;
    private final SourceQuestionPolicy sourcePolicy;

    public QuizServiceImpl(QuizMapper quizMapper,
                           QuizItemMapper quizItemMapper,
                           QuizAnswerMapper quizAnswerMapper,
                           QuestionMapper questionMapper,
                           QuestionKnowledgeMapper questionKnowledgeMapper,
                           ReviewService reviewService, ObjectMapper objectMapper,
                           ContentKnowledgeClient contentKnowledgeClient,
                           QuizReviewOutboxService outboxService,
                           SourceQuestionPolicy sourcePolicy) {
        this.quizMapper = quizMapper;
        this.quizItemMapper = quizItemMapper;
        this.quizAnswerMapper = quizAnswerMapper;
        this.questionMapper = questionMapper;
        this.questionKnowledgeMapper = questionKnowledgeMapper;
        this.reviewService = reviewService;
        this.objectMapper = objectMapper;
        this.contentKnowledgeClient = contentKnowledgeClient;
        this.outboxService = outboxService;
        this.sourcePolicy = sourcePolicy;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public Long create(QuizCreateRequest request) {
        Long userId = UserContext.requireUserId();
        if (request.getBlueprint() != null
                && request.getBlueprint().getItems() != null
                && !request.getBlueprint().getItems().isEmpty()) {
            return createFromBlueprint(userId, request);
        }

        if (request.getQuestionIds() != null && !request.getQuestionIds().isEmpty()) {
            return createFromQuestionIds(userId, request);
        }

        CourseSourceScope scope = sourcePolicy.resolve(userId, request.getCourseId());
        int count = request.getCount() == null ? 10 : Math.max(1, Math.min(request.getCount(), 50));
        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("deleted", 0);
        wrapper.eq("course_id", request.getCourseId());
        wrapper.eq("review_status", "ACCEPTED");
        wrapper.in("type", OBJECTIVE_TYPES);
        sourcePolicy.applyEligibility(wrapper, scope);
        wrapper.last("ORDER BY RAND() LIMIT " + count);

        List<Question> questions = questionMapper.selectList(wrapper);
        if (questions.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    "这门课还没有老师提供资料或真实考题里的可用客观题");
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

    /** 按指定题目顺序组卷，用于预测题/真题整套卷 */
    private Long createFromQuestionIds(Long userId, QuizCreateRequest request) {
        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("deleted", 0);
        wrapper.eq("course_id", request.getCourseId());
        wrapper.eq("review_status", "ACCEPTED");
        wrapper.in("type", OBJECTIVE_TYPES);
        wrapper.in("id", request.getQuestionIds());
        List<Question> found = questionMapper.selectList(wrapper);
        Map<Long, Question> byId = new HashMap<>();
        for (Question q : found) {
            byId.put(q.getId(), q);
        }
        List<Question> questions = new ArrayList<>();
        for (Long id : request.getQuestionIds()) {
            Question q = byId.get(id);
            if (q != null && !questions.contains(q)) {
                questions.add(q);
            }
        }
        if (questions.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "指定的题目里没有可组卷的客观题");
        }

        Quiz quiz = new Quiz();
        quiz.setUserId(userId);
        quiz.setCourseId(request.getCourseId());
        quiz.setTitle(request.getTitle() == null || request.getTitle().isBlank()
                ? "整套试卷 " + LocalDateTime.now().toLocalDate()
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

    /** 按蓝图组卷：每种题型按数量抽题，优先覆盖老师范围知识点，缺少的题型明确留下缺口。 */
    private Long createFromBlueprint(Long userId, QuizCreateRequest request) {
        CourseSourceScope scope = sourcePolicy.resolve(userId, request.getCourseId());
        List<Question> eligible = loadEligibleQuestions(userId, request.getCourseId(), scope);
        if (eligible.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    "老师提供资料和真实考题里还没有可用于组卷的题目");
        }
        Map<Long, List<Long>> questionToKnowledge = loadQuestionKnowledge(eligible);
        List<Long> teacherOrder = new ArrayList<>(scope.teacherKnowledgeIds());
        Set<Long> teacherKnowledge = new LinkedHashSet<>(teacherOrder);
        Set<Long> coveredTeacher = new LinkedHashSet<>();
        Set<Long> used = new LinkedHashSet<>();
        List<QuizItem> items = new ArrayList<>();
        Map<String, Integer> actualByType = new LinkedHashMap<>();
        double totalScore = 0;
        int sort = 1;

        for (QuizCreateRequest.Item spec : request.getBlueprint().getItems()) {
            String type = spec.getType() == null ? "" : spec.getType().toUpperCase();
            boolean chainItem = "CHAIN".equals(type);
            if (!chainItem && !OBJECTIVE_TYPES.contains(type)) {
                continue;
            }
            int need = spec.getCount() == null ? 1 : Math.max(1, Math.min(spec.getCount(), 50));
            double score = spec.getScore() == null ? 1 : Math.max(0.5, spec.getScore());

            List<Question> pool = new ArrayList<>();
            for (Question question : eligible) {
                if (used.contains(question.getId()) || question.getType() == null) {
                    continue;
                }
                boolean matches = chainItem
                        ? question.getChainId() != null
                        : type.equalsIgnoreCase(question.getType())
                        && OBJECTIVE_TYPES.contains(question.getType().toUpperCase());
                if (matches) {
                    pool.add(question);
                }
            }
            List<Question> picked = selectByCoverage(pool, need, teacherOrder, teacherKnowledge,
                    questionToKnowledge, coveredTeacher, used);
            actualByType.merge(type, picked.size(), Integer::sum);
            for (Question question : picked) {
                QuizItem item = new QuizItem();
                item.setQuestionId(question.getId());
                item.setSort(sort++);
                item.setScore(score);
                items.add(item);
                totalScore += score;
            }
        }

        if (items.isEmpty()) {
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    "老师提供资料和真实考题里没有符合考核方案题型的题目");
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
        quiz.setBlueprintJson(blueprintSnapshot(request.getBlueprint(), actualByType));
        quiz.setStatus(0);
        quiz.setCreatedAt(LocalDateTime.now());
        quizMapper.insert(quiz);

        for (QuizItem item : items) {
            item.setQuizId(quiz.getId());
            quizItemMapper.insert(item);
        }
        return quiz.getId();
    }

    private List<Question> loadEligibleQuestions(Long userId, Long courseId, CourseSourceScope scope) {
        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId)
                .eq("deleted", 0)
                .eq("course_id", courseId)
                .eq("review_status", "ACCEPTED");
        sourcePolicy.applyEligibility(wrapper, scope);
        wrapper.orderByAsc("id");
        return questionMapper.selectList(wrapper);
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

    /**
     * 同题型内先找出能覆盖尚未覆盖老师知识点的题；优先大纲/作业高优先级知识点。
     * 没有可补覆盖的题时，只在来源合格的候选题里按洗牌顺序补足，不跨来源/不跨题型凑数。
     */
    private List<Question> selectByCoverage(List<Question> pool, int need, List<Long> teacherOrder,
                                            Set<Long> teacherKnowledge, Map<Long, List<Long>> questionToKnowledge,
                                            Set<Long> coveredTeacher, Set<Long> used) {
        List<Question> remaining = new ArrayList<>(pool);
        java.util.Collections.shuffle(remaining);
        List<Question> picked = new ArrayList<>();
        while (picked.size() < need && !remaining.isEmpty()) {
            Question chosen = null;
            for (Long knowledgeId : teacherOrder) {
                if (coveredTeacher.contains(knowledgeId)) {
                    continue;
                }
                int bestExtra = -1;
                for (Question question : remaining) {
                    List<Long> linked = questionToKnowledge.getOrDefault(question.getId(), List.of());
                    if (!linked.contains(knowledgeId)) {
                        continue;
                    }
                    int extra = 0;
                    for (Long id : linked) {
                        if (teacherKnowledge.contains(id) && !coveredTeacher.contains(id)) {
                            extra++;
                        }
                    }
                    if (extra > bestExtra) {
                        chosen = question;
                        bestExtra = extra;
                    }
                }
                if (chosen != null) {
                    break;
                }
            }
            if (chosen == null) {
                chosen = remaining.get(0);
            }
            remaining.remove(chosen);
            used.add(chosen.getId());
            picked.add(chosen);
            for (Long knowledgeId : questionToKnowledge.getOrDefault(chosen.getId(), List.of())) {
                if (teacherKnowledge.contains(knowledgeId)) {
                    coveredTeacher.add(knowledgeId);
                }
            }
        }
        return picked;
    }

    private String blueprintSnapshot(QuizCreateRequest.Blueprint blueprint, Map<String, Integer> actualByType) {
        try {
            JsonNode node = objectMapper.valueToTree(blueprint);
            if (node instanceof ObjectNode objectNode) {
                objectNode.set("actualByType", objectMapper.valueToTree(actualByType));
            }
            return objectMapper.writeValueAsString(node);
        } catch (Exception e) {
            return null;
        }
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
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
        List<Question> selectedQuestions = new ArrayList<>();
        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) {
                continue;
            }
            selectedQuestions.add(question);
            QuizQuestionVO q = new QuizQuestionVO();
            q.setQuestionId(question.getId());
            q.setType(question.getType());
            q.setStem(question.getStem());
            q.setOptions(JsonConverter.toList(question.getOptions()));
            q.setDifficulty(question.getDifficulty());
            q.setSort(item.getSort());
            q.setScore(item.getScore());
            q.setChainName(question.getChainName());
            questions.add(q);
        }
        vo.setQuestions(questions);

        Map<Long, List<Long>> questionToKnowledge = loadQuestionKnowledge(selectedQuestions);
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
            knowledgeIds.addAll(questionToKnowledge.getOrDefault(question.getId(), List.of()));
        }
        vo.setTypeDistribution(typeDist);
        vo.setDifficultyDistribution(difficultyDist);
        vo.setCoveredKnowledgeCount(knowledgeIds.size());

        try {
            var all = contentKnowledgeClient
                    .byCourse(UserContext.requireUserId(), quiz.getCourseId()).getData();
            int totalKnowledge = all == null ? 0 : all.size();
            vo.setKnowledgeCount(totalKnowledge);
            vo.setCoverage(totalKnowledge == 0 ? 0.0
                    : Math.round(knowledgeIds.size() * 1000.0 / totalKnowledge) / 10.0);
        } catch (Exception e) {
            vo.setKnowledgeCount(0);
            vo.setCoverage(0.0);
        }

        Set<Long> chainIds = new LinkedHashSet<>();
        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question != null && question.getChainId() != null) chainIds.add(question.getChainId());
        }
        try {
            Long chainTotal = contentKnowledgeClient.chainCount(UserContext.requireUserId(), quiz.getCourseId()).getData();
            int totalChains = chainTotal == null ? 0 : chainTotal.intValue();
            vo.setChainCount(totalChains);
            vo.setCoveredChainCount(chainIds.size());
            vo.setChainCoverage(totalChains == 0 ? 0.0
                    : Math.round(chainIds.size() * 1000.0 / totalChains) / 10.0);
        } catch (Exception e) {
            vo.setChainCount(0);
            vo.setCoveredChainCount(chainIds.size());
            vo.setChainCoverage(0.0);
        }

        try {
            CourseSourceScope sourceScope = sourcePolicy.resolve(quiz.getUserId(), quiz.getCourseId());
            Set<Long> teacherKnowledge = new LinkedHashSet<>(sourceScope.teacherKnowledgeIds());
            Set<Long> outlineKnowledge = new LinkedHashSet<>(sourceScope.outlineKnowledgeIds());
            int coveredTeacher = (int) knowledgeIds.stream().filter(teacherKnowledge::contains).count();
            int coveredOutline = (int) knowledgeIds.stream().filter(outlineKnowledge::contains).count();
            vo.setTeacherKnowledgeCount(teacherKnowledge.size());
            vo.setCoveredTeacherKnowledgeCount(coveredTeacher);
            vo.setTeacherCoverage(percent(coveredTeacher, teacherKnowledge.size()));
            vo.setOutlineKnowledgeCount(outlineKnowledge.size());
            vo.setCoveredOutlineKnowledgeCount(coveredOutline);
            vo.setOutlineCoverage(percent(coveredOutline, outlineKnowledge.size()));
        } catch (Exception e) {
            log.warn("读取组卷来源覆盖失败 quizId={}: {}", quizId, e.getMessage());
        }

        if (quiz.getBlueprintJson() != null && !quiz.getBlueprintJson().isBlank()) {
            try {
                JsonNode bp = objectMapper.readTree(quiz.getBlueprintJson());
                double requestedScore = bp.path("totalScore").asDouble(0);
                vo.setRequestedTotalScore(requestedScore);
                int requested = 0;
                Map<String, Integer> requestedByType = new LinkedHashMap<>();
                for (JsonNode item : bp.path("items")) {
                    int count = item.path("count").asInt(0);
                    requested += count;
                    String type = item.path("type").asText("").toUpperCase();
                    if (!type.isBlank()) {
                        requestedByType.merge(type, count, Integer::sum);
                    }
                }
                vo.setRequestedQuestionCount(requested);
                Map<String, Integer> actualByType = new LinkedHashMap<>();
                JsonNode actualNode = bp.get("actualByType");
                if (actualNode != null && actualNode.isObject()) {
                    actualNode.fields().forEachRemaining(entry -> actualByType.put(entry.getKey(), entry.getValue().asInt(0)));
                } else {
                    for (String type : requestedByType.keySet()) {
                        if ("CHAIN".equals(type)) {
                            actualByType.put(type, chainIds.size());
                        } else {
                            actualByType.put(type, typeDist.getOrDefault(type, 0));
                        }
                    }
                }
                vo.setBlueprintMessage(blueprintMessage(requested, requestedScore, questions.size(),
                        quiz.getTotalScore() == null ? 0 : quiz.getTotalScore(), requestedByType, actualByType));
            } catch (Exception ignored) {
                // 蓝图快照坏了不影响看卷子
            }
        }
        return vo;
    }

    private String blueprintMessage(int requested, double requestedScore, int actual, double actualScore,
                                    Map<String, Integer> requestedByType, Map<String, Integer> actualByType) {
        if (requested <= 0) {
            return "";
        }
        boolean quantityGap = actual < requested;
        boolean scoreGap = actualScore + 0.001 < requestedScore;
        if (!quantityGap && !scoreGap) {
            return "";
        }
        StringBuilder message = new StringBuilder();
        message.append("考核方案要求 ").append(requested).append(" 题 / ")
                .append(plainNumber(requestedScore)).append(" 分；老师提供资料与真实考题里实际可组 ")
                .append(actual).append(" 题 / ").append(plainNumber(actualScore)).append(" 分。缺少：");
        List<String> gaps = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : requestedByType.entrySet()) {
            int actualCount = actualByType.getOrDefault(entry.getKey(), 0);
            if (actualCount < entry.getValue()) {
                gaps.add(typeLabel(entry.getKey()) + " " + (entry.getValue() - actualCount) + " 题");
            }
        }
        if (gaps.isEmpty()) {
            message.append("题量/分值不足");
        } else {
            message.append(String.join("、", gaps));
        }
        message.append("。未用来源待确认的旧题凑数。");
        return message.toString();
    }

    private String typeLabel(String type) {
        return switch (type) {
            case "SINGLE" -> "单选";
            case "MULTIPLE" -> "多选";
            case "JUDGE" -> "判断";
            case "BLANK" -> "填空";
            case "CHAIN" -> "知识串";
            default -> type;
        };
    }

    private String plainNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private double percent(int covered, int total) {
        return total == 0 ? 0.0 : Math.round(covered * 1000.0 / total) / 10.0;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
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
        int selfReviewCount = 0;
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
            boolean objective = OBJECTIVE_TYPES.contains(question.getType());
            double score = objective && !yours.isEmpty()
                    ? AnswerJudge.judge(question.getType(), correct, yours) : 0;

            if (objective) {
                double itemScore = item.getScore() == null ? 1 : item.getScore();
                possible += itemScore;
                earned += score * itemScore;
                if (score >= 1.0) {
                    correctCount++;
                }
            } else {
                selfReviewCount++;
            }

            QuizAnswer answer = new QuizAnswer();
            answer.setQuizId(quizId);
            answer.setQuestionId(question.getId());
            answer.setUserAnswer(JsonConverter.toJson(yours));
            answer.setScore(score);
            answer.setCorrect(objective && score >= 1.0 ? 1 : 0);
            answer.setCreatedAt(LocalDateTime.now());
            quizAnswerMapper.insert(answer);

            // 主观题不自动判分，也不把 0 分写进复习掌握度
            if (objective) {
                reviewAfterCommit.add(new long[]{question.getId(), Math.round(score * 100)});
            }

            QuizResultVO.Item resultItem = new QuizResultVO.Item();
            resultItem.setQuestionId(question.getId());
            resultItem.setType(question.getType());
            resultItem.setStem(question.getStem());
            resultItem.setYourAnswer(yours);
            resultItem.setCorrectAnswer(correct);
            resultItem.setScore(score);
            resultItem.setAnalysis(question.getAnalysis());
            resultItem.setSelfReview(!objective);
            resultItem.setChainName(question.getChainName());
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

        outboxService.enqueue(quizId, quiz.getUserId(), reviewAfterCommit);
        applyReviewsAfterCommit(quizId);

        QuizResultVO vo = new QuizResultVO();
        vo.setQuizId(quizId);
        vo.setScore(quiz.getScore());
        vo.setEarnedScore(Math.round(earned * 10) / 10.0);
        vo.setTotalScore(Math.round(possible * 10) / 10.0);
        vo.setTotal(items.size());
        vo.setCorrectCount(correctCount);
        vo.setSelfReviewCount(selfReviewCount);
        vo.setItems(resultItems);
        return vo;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public QuizResultVO result(Long quizId) {
        Quiz quiz = findOwnedQuiz(quizId);
        if (quiz.getStatus() != 1) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "交卷后才能查看结果");
        }
        List<QuizItem> items = listItems(quizId);
        List<Long> ids = collectIds(items);
        Map<Long, Question> questionMap = loadQuestions(ids);
        Map<Long, QuizAnswer> answerMap = new HashMap<>();
        for (QuizAnswer answer : quizAnswerMapper.selectList(new QueryWrapper<QuizAnswer>().eq("quiz_id", quizId))) {
            answerMap.put(answer.getQuestionId(), answer);
        }
        int correctCount = 0;
        int selfReviewCount = 0;
        double earned = 0;
        double possible = 0;
        List<QuizResultVO.Item> resultItems = new ArrayList<>();
        for (QuizItem item : items) {
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) continue;
            QuizAnswer answer = answerMap.get(item.getQuestionId());
            List<String> yours = answer == null ? List.of() : JsonConverter.toList(answer.getUserAnswer());
            boolean objective = OBJECTIVE_TYPES.contains(question.getType());
            double score = answer == null || answer.getScore() == null ? 0 : answer.getScore();
            if (objective) {
                double itemScore = item.getScore() == null ? 1 : item.getScore();
                possible += itemScore;
                earned += score * itemScore;
                if (score >= 1.0) correctCount++;
            } else {
                selfReviewCount++;
            }
            QuizResultVO.Item resultItem = new QuizResultVO.Item();
            resultItem.setQuestionId(question.getId());
            resultItem.setType(question.getType());
            resultItem.setStem(question.getStem());
            resultItem.setYourAnswer(yours);
            resultItem.setCorrectAnswer(JsonConverter.toList(question.getAnswer()));
            resultItem.setScore(score);
            resultItem.setAnalysis(question.getAnalysis());
            resultItem.setSelfReview(!objective);
            resultItem.setChainName(question.getChainName());
            resultItem.setSelfRating(answer == null ? null : answer.getSelfRating());
            resultItems.add(resultItem);
        }
        QuizResultVO vo = new QuizResultVO();
        vo.setQuizId(quizId);
        vo.setScore(quiz.getScore() == null ? 0 : quiz.getScore());
        vo.setEarnedScore(Math.round(earned * 10) / 10.0);
        vo.setTotalScore(Math.round(possible * 10) / 10.0);
        vo.setTotal(items.size());
        vo.setCorrectCount(correctCount);
        vo.setSelfReviewCount(selfReviewCount);
        vo.setItems(resultItems);
        return vo;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public int selfReview(Long quizId, java.util.Map<Long, Integer> ratings) {
        if (ratings == null || ratings.isEmpty()) return 0;
        Quiz quiz = findOwnedQuiz(quizId);
        if (quiz.getStatus() != 1) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "交卷后才能自评");
        }
        List<QuizItem> items = listItems(quizId);
        List<Long> ids = collectIds(items);
        Map<Long, Question> questionMap = loadQuestions(ids);
        int saved = 0;
        for (QuizItem item : items) {
            Integer rating = ratings.get(item.getQuestionId());
            if (rating == null || (rating != 0 && rating != 1 && rating != 2)) continue;
            Question question = questionMap.get(item.getQuestionId());
            if (question == null || OBJECTIVE_TYPES.contains(question.getType())) continue;
            QuizAnswer existing = quizAnswerMapper.selectOne(new QueryWrapper<QuizAnswer>()
                    .eq("quiz_id", quizId).eq("question_id", question.getId()).last("LIMIT 1"));
            reviewService.rateQuestion(question.getId(), rating, 0L,
                    existing == null ? null : existing.getUserAnswer());
            if (existing != null) {
                existing.setSelfRating(rating);
                quizAnswerMapper.updateById(existing);
            }
            saved++;
        }
        return saved;
    }

    private void applyReviewsAfterCommit(Long quizId) {
        Runnable apply = () -> outboxService.processQuiz(quizId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
                @Override
                public void afterCommit() {
                    try {
                        apply.run();
                    } catch (Exception e) {
                        // outbox 已落库，定时任务会继续补投
                        log.warn("交卷后复习回流立即处理失败，等待 outbox 补投 quizId={}", quizId, e);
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

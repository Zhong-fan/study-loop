package com.studyloop.practice.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.Result;
import com.studyloop.practice.client.AiGradeClient;
import com.studyloop.practice.client.AttemptPayload;
import com.studyloop.practice.client.InsightClient;
import com.studyloop.practice.client.MasteryDue;
import com.studyloop.practice.entity.Attempt;
import com.studyloop.practice.entity.AttemptDetail;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.QuestionKnowledge;
import com.studyloop.practice.entity.QuestionRubric;
import com.studyloop.practice.judge.AnswerJudge;
import com.studyloop.practice.mapper.AttemptDetailMapper;
import com.studyloop.practice.mapper.AttemptMapper;
import com.studyloop.practice.mapper.QuestionKnowledgeMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.mapper.QuestionRubricMapper;
import com.studyloop.practice.service.ReviewService;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.AnswerResultVO;
import com.studyloop.practice.vo.DueQueueVO;
import com.studyloop.practice.vo.DueQuestionVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 练习业务。
 * <p>
 * 一次作答 = 写 attempt 流水 + 回调 insight 更新掌握度。
 * 下次复习时间取 insight 的返回值，练习服务不再自己算间隔。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class ReviewServiceImpl implements ReviewService {

    /** 单次最多取多少道，防止一口气给人 500 道 */
    private static final int MAX_LIMIT = 200;

    private static final Logger LOG = LoggerFactory.getLogger(ReviewServiceImpl.class);

    private final QuestionMapper questionMapper;
    private final AttemptMapper attemptMapper;
    private final AttemptDetailMapper attemptDetailMapper;
    private final QuestionKnowledgeMapper questionKnowledgeMapper;
    private final InsightClient insightClient;
    private final AiGradeClient aiGradeClient;
    private final QuestionRubricMapper rubricMapper;
    private final PlatformTransactionManager transactionManager;

    public ReviewServiceImpl(QuestionMapper questionMapper,
                             AttemptMapper attemptMapper,
                             AttemptDetailMapper attemptDetailMapper,
                             QuestionKnowledgeMapper questionKnowledgeMapper,
                             InsightClient insightClient,
                             AiGradeClient aiGradeClient,
                             QuestionRubricMapper rubricMapper,
                             PlatformTransactionManager transactionManager) {
        this.questionMapper = questionMapper;
        this.attemptMapper = attemptMapper;
        this.attemptDetailMapper = attemptDetailMapper;
        this.questionKnowledgeMapper = questionKnowledgeMapper;
        this.insightClient = insightClient;
        this.aiGradeClient = aiGradeClient;
        this.rubricMapper = rubricMapper;
        this.transactionManager = transactionManager;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public DueQueueVO dueQuestions(int limit, Long courseId) {
        Long userId = UserContext.requireUserId();
        int size = limit <= 0 ? 20 : Math.min(limit, MAX_LIMIT);
        DueQueueVO queue = new DueQueueVO();

        List<Long> knowledgeIds;
        Set<Long> transferKnowledgeIds = new HashSet<>();
        try {
            Result<List<MasteryDue>> response = insightClient.due(userId, courseId);
            if (response == null || response.getData() == null || response.getData().isEmpty()) {
                return queue;
            }
            List<MasteryDue> dueList = response.getData();
            knowledgeIds = dueList.stream()
                    .map(MasteryDue::getKnowledgeId)
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .toList();
            transferKnowledgeIds = dueList.stream()
                    .filter(m -> m.getKnowledgeId() != null && Integer.valueOf(1).equals(m.getTransferFlag()))
                    .map(MasteryDue::getKnowledgeId)
                    .collect(java.util.stream.Collectors.toSet());
        } catch (Exception e) {
            // 覆盖服务不可用时返回空队列，不要在练习服务里硬编码一套排期
            LOG.warn("取今日待练失败: {}", e.getMessage());
            return queue;
        }

        // 多知识点题目：主知识点之外，关联知识点也可能到期，
        // 所以先把 question_knowledge 里命中的题目一并捞出来
        Set<Long> linkedQuestionIds = questionKnowledgeMapper.selectList(
                        new QueryWrapper<QuestionKnowledge>().in("knowledge_id", knowledgeIds))
                .stream()
                .map(QuestionKnowledge::getQuestionId)
                .collect(java.util.stream.Collectors.toSet());

        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("deleted", 0);
        wrapper.eq("review_status", "ACCEPTED");
        if (courseId != null) {
            wrapper.eq("course_id", courseId);
        }
        if (linkedQuestionIds.isEmpty()) {
            wrapper.in("knowledge_id", knowledgeIds);
        } else {
            wrapper.and(w -> w.in("id", linkedQuestionIds).or().in("knowledge_id", knowledgeIds));
        }
        if (transferKnowledgeIds.isEmpty()) {
            wrapper.orderByAsc("knowledge_id");
            wrapper.last("limit " + size);
        } else {
            // 换问法就不会的知识点：综合题（多知识点/综合类型）优先，其次仍是这些知识点的题
            String transferIn = transferKnowledgeIds.stream().map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(","));
            String grounded = "(knowledge_id IN (" + transferIn + ") OR id IN "
                    + "(SELECT question_id FROM question_knowledge WHERE knowledge_id IN (" + transferIn + ")))";
            wrapper.last("ORDER BY CASE "
                    + "WHEN (type = 'COMPOSITE' OR id IN "
                    + "(SELECT question_id FROM question_knowledge GROUP BY question_id HAVING COUNT(*) > 1)) "
                    + "AND " + grounded + " THEN 0 "
                    + "WHEN " + grounded + " THEN 1 ELSE 2 END, "
                    + "knowledge_id ASC LIMIT " + size);
        }

        for (Question question : questionMapper.selectList(wrapper)) {
            DueQuestionVO vo = new DueQuestionVO();
            vo.setQuestionId(question.getId());
            vo.setKnowledgeId(question.getKnowledgeId());
            vo.setType(question.getType());
            vo.setStem(question.getStem());
            vo.setOptions(JsonConverter.toList(question.getOptions()));
            vo.setDifficulty(question.getDifficulty());
            queue.getQuestions().add(vo);
        }

        // pending 应该表示"没有任何可用题目"，不能只根据前 size 道题判断：
        // 超过 limit 的题、以及通过 question_knowledge 关联的题也算有题。
        QueryWrapper<Question> coverageWrapper = new QueryWrapper<>();
        coverageWrapper.select("id", "knowledge_id");
        coverageWrapper.eq("user_id", userId);
        coverageWrapper.eq("deleted", 0);
        coverageWrapper.eq("review_status", "ACCEPTED");
        if (courseId != null) {
            coverageWrapper.eq("course_id", courseId);
        }
        if (linkedQuestionIds.isEmpty()) {
            coverageWrapper.in("knowledge_id", knowledgeIds);
        } else {
            coverageWrapper.and(w -> w.in("id", linkedQuestionIds).or().in("knowledge_id", knowledgeIds));
        }
        List<Question> allDueQuestions = questionMapper.selectList(coverageWrapper);
        Set<Long> withQuestion = new HashSet<>();
        List<Long> allDueQuestionIds = new ArrayList<>();
        for (Question question : allDueQuestions) {
            if (question.getKnowledgeId() != null) {
                withQuestion.add(question.getKnowledgeId());
            }
            allDueQuestionIds.add(question.getId());
        }
        if (!allDueQuestionIds.isEmpty()) {
            Set<Long> dueKnowledge = new HashSet<>(knowledgeIds);
            for (QuestionKnowledge link : questionKnowledgeMapper.selectList(
                    new QueryWrapper<QuestionKnowledge>().in("question_id", allDueQuestionIds))) {
                if (dueKnowledge.contains(link.getKnowledgeId())) {
                    withQuestion.add(link.getKnowledgeId());
                }
            }
        }

        for (Long knowledgeId : knowledgeIds) {
            if (!withQuestion.contains(knowledgeId)) {
                queue.getPendingKnowledgeIds().add(knowledgeId);
            }
        }
        return queue;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public AnswerResultVO answerQuestion(Long questionId, List<String> answer, Long costMs) {
        Question question = findOwned(questionId);
        if (!AnswerJudge.autoGradable(question.getType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该题型不支持自动判分，请使用自评接口");
        }

        List<String> correct = JsonConverter.toList(question.getAnswer());
        double score = AnswerJudge.judge(question.getType(), correct, answer);

        int rating;
        if (score >= 1.0) {
            rating = 2;
        } else if (score > 0) {
            rating = 1;
        } else {
            rating = 0;
        }
        return applyResult(question, rating, score, costMs == null ? 0L : costMs, "AUTO", JsonConverter.toJson(answer), null);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public AnswerResultVO rateQuestion(Long questionId, int rating, Long costMs) {
        return rateQuestion(questionId, rating, costMs, null);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public AnswerResultVO rateQuestion(Long questionId, int rating, Long costMs, String userAnswer) {
        Question question = findOwned(questionId);
        double score = rating == 2 ? 1.0 : (rating == 1 ? 0.5 : 0);
        return applyResult(question, rating, score, costMs == null ? 0L : costMs, "SELF", userAnswer, null);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void applyQuizReview(Long userId, Long questionId, int rating, Long outboxId) {
        Question question = findOwnedByUser(userId, questionId);
        double score = rating == 2 ? 1.0 : (rating == 1 ? 0.5 : 0);
        applyResult(question, rating, score, 0L, "SELF", null, outboxId);
    }

    private Question findOwnedByUser(Long userId, Long questionId) {
        Question question = questionMapper.selectById(questionId);
        if (question == null || question.getDeleted() == 1 || !userId.equals(question.getUserId())
                || !"ACCEPTED".equals(question.getReviewStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在或未通过审核");
        }
        return question;
    }

    /**
     * 写流水 → 回调覆盖服务 → 用返回的下次复习日期组装结果。
     */
    private AnswerResultVO applyResult(Question question, int rating, double score,
                                       Long costMs, String grader, String userAnswer, Long outboxId) {
        Attempt attempt = new Attempt();
        attempt.setUserId(question.getUserId());
        attempt.setQuestionId(question.getId());
        attempt.setOutboxId(outboxId);
        attempt.setKnowledgeId(question.getKnowledgeId());
        attempt.setScore(score);
        attempt.setGrader(grader);
        attempt.setCostMs(costMs);
        attempt.setUserAnswer(userAnswer);
        attempt.setAnsweredAt(LocalDateTime.now());
        attempt.setSynced(0);

        // 把这道题的得分拆到每个知识点：单点题记 surface，多知识点题记 deep
        List<QuestionKnowledge> links = questionKnowledgeMapper.selectList(
                new QueryWrapper<QuestionKnowledge>().eq("question_id", question.getId()));
        List<AttemptPayload.Detail> details = buildDetails(question, links, score);

        // 只把 attempt + details 放进短事务；远程投影在提交后单独做
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        try {
            template.executeWithoutResult(status -> {
                attemptMapper.insert(attempt);
                for (AttemptPayload.Detail detail : details) {
                    AttemptDetail row = new AttemptDetail();
                    row.setAttemptId(attempt.getId());
                    row.setKnowledgeId(detail.knowledgeId());
                    row.setQuestionType(question.getType());
                    row.setContext(detail.context());
                    row.setWeight(detail.weight());
                    row.setScore(detail.score());
                    attemptDetailMapper.insert(row);
                }
            });
        } catch (org.springframework.dao.DuplicateKeyException e) {
            if (outboxId != null) {
                // outbox 重投：同一 outboxId 已写过 attempt，视为成功
                return null;
            }
            throw e;
        }

        // attempt 已经提交；掌握度是投影，失败只标记，下次重试
        LocalDate next = LocalDate.now().plusDays(1);
        boolean synced = true;
        if (!details.isEmpty()) {
            SyncOutcome outcome = pushMastery(question.getUserId(), attempt,
                    new AttemptPayload(attempt.getId(), question.getKnowledgeId(),
                            question.getCourseId(), rating >= 1, details));
            synced = outcome.ok();
            if (outcome.ok() && outcome.due() != null && outcome.due().getNextReview() != null) {
                next = outcome.due().getNextReview();
            }
        }
        markSync(attempt.getId(), synced, synced ? null : "投影服务暂不可用");
        attempt.setSynced(synced ? 1 : 0);

        AnswerResultVO result = new AnswerResultVO();
        result.setScore(score);
        result.setRating(rating);
        result.setNextDueDate(next);
        result.setMasterySynced(synced);
        result.setCorrectAnswer(JsonConverter.toList(question.getAnswer()));
        result.setAnalysis(question.getAnalysis());
        return result;
    }

    /**
     * 把作答事件推给覆盖服务。
     * <p>
     * 注意：code == 0 就代表服务端已受理——包括「这个 attempt 已经投影过」的幂等重复，
     * 此时 data 可能为 null，不能当作失败，否则会永远重试。
     */
    private SyncOutcome pushMastery(Long userId, Attempt attempt, AttemptPayload payload) {
        try {
            Result<MasteryDue> response = insightClient.record(userId, payload);
            if (response != null && response.getCode() == 0) {
                return new SyncOutcome(true, response.getData());
            }
            LOG.warn("掌握度投影失败 attempt={} code={}", attempt.getId(),
                    response == null ? "null" : response.getCode());
        } catch (Exception e) {
            LOG.warn("掌握度投影异常 attempt={}: {}", attempt.getId(), e.getMessage());
        }
        return new SyncOutcome(false, null);
    }

    /** ok=服务端已受理（含幂等重复），due 可能为 null */
    private record SyncOutcome(boolean ok, MasteryDue due) {
    }

    private void markSync(Long attemptId, boolean synced, String error) {
        UpdateWrapper<Attempt> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", attemptId);
        wrapper.set("synced", synced ? 1 : 0);
        if (error == null) {
            wrapper.set("last_sync_error", null);
        } else {
            wrapper.set("last_sync_error", error.length() > 190 ? error.substring(0, 190) : error);
        }
        attemptMapper.update(null, wrapper);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int retryUnsynced(int limit) {
        List<Attempt> pending = attemptMapper.selectList(new QueryWrapper<Attempt>()
                .eq("synced", 0)
                .lt("sync_attempts", 10)
                .orderByAsc("id")
                .last("limit " + Math.max(1, Math.min(limit, 200))));
        int success = 0;
        for (Attempt attempt : pending) {
            Question question = questionMapper.selectById(attempt.getQuestionId());
            if (question == null) {
                continue;
            }
            List<AttemptDetail> rows = attemptDetailMapper.selectList(
                    new QueryWrapper<AttemptDetail>().eq("attempt_id", attempt.getId()));
            List<AttemptPayload.Detail> details = new ArrayList<>();
            for (AttemptDetail row : rows) {
                details.add(new AttemptPayload.Detail(row.getKnowledgeId(), row.getContext(),
                        row.getScore(), row.getWeight()));
            }
            if (details.isEmpty()) {
                continue;
            }
            SyncOutcome outcome = pushMastery(attempt.getUserId(), attempt,
                    new AttemptPayload(attempt.getId(), attempt.getKnowledgeId(),
                            question.getCourseId(), attempt.getScore() != null && attempt.getScore() >= 1,
                            details));
            if (outcome.ok()) {
                markSync(attempt.getId(), true, null);
                success++;
            } else {
                int nextAttempts = (attempt.getSyncAttempts() == null ? 0 : attempt.getSyncAttempts()) + 1;
                UpdateWrapper<Attempt> wrapper = new UpdateWrapper<>();
                wrapper.eq("id", attempt.getId());
                wrapper.setSql("sync_attempts = sync_attempts + 1");
                if (nextAttempts >= 10) {
                    wrapper.set("last_sync_error", "超过重试上限，需人工介入");
                    LOG.error("掌握度补投失败超过上限 attempt={}，需要人工处理", attempt.getId());
                } else {
                    wrapper.set("last_sync_error", "重试失败");
                }
                attemptMapper.update(null, wrapper);
            }
        }
        return success;
    }

    /**
     * 一道题的得分拆到知识点。
     * 只挂一个知识点算单点情境，挂多个（或题型是综合题）算综合情境。
     */
    private List<AttemptPayload.Detail> buildDetails(Question question, List<QuestionKnowledge> links, double score) {
        List<AttemptPayload.Detail> details = new ArrayList<>();
        if (links != null && !links.isEmpty()) {
            boolean composite = links.size() > 1 || "COMPOSITE".equalsIgnoreCase(question.getType());
            for (QuestionKnowledge link : links) {
                details.add(new AttemptPayload.Detail(link.getKnowledgeId(),
                        composite ? "COMPOSITE" : "SINGLE",
                        score,
                        link.getWeight() == null ? 1.0 : link.getWeight()));
            }
        } else if (question.getKnowledgeId() != null) {
            // 老数据没有关联表，退回单知识点
            details.add(new AttemptPayload.Detail(question.getKnowledgeId(), "SINGLE", score, 1.0));
        }
        return details;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> aiGrade(Long questionId, String answer) {
        Question question = findOwned(questionId);
        String type = question.getType() == null ? "" : question.getType().toUpperCase();
        if (!"SHORT".equals(type) && !"COMPOSITE".equals(type) && !"SUBJECTIVE".equals(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有简答/主观/综合题支持 AI 判分");
        }
        if (answer == null || answer.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请先填写学生作答");
        }

        List<QuestionRubric> rubrics = rubricMapper.selectList(
                new QueryWrapper<QuestionRubric>().eq("question_id", questionId).orderByAsc("sub_no"));
        StringBuilder reference = new StringBuilder();
        if (!rubrics.isEmpty()) {
            for (QuestionRubric rubric : rubrics) {
                reference.append(rubric.getSubNo() == null ? "-" : rubric.getSubNo()).append(". ")
                        .append(rubric.getPointText() == null ? "" : rubric.getPointText());
                if (rubric.getScore() != null) {
                    reference.append("（").append(rubric.getScore()).append(" 分）");
                }
                reference.append("\n");
            }
        } else {
            reference.append(String.join("；", JsonConverter.toList(question.getAnswer())));
            if (question.getAnalysis() != null) {
                reference.append("\n解析：").append(question.getAnalysis());
            }
        }

        Map<String, Object> body = new HashMap<>();
        body.put("knowledgeId", question.getKnowledgeId());
        body.put("stem", question.getStem());
        body.put("reference", reference.toString());
        body.put("answer", answer);

        Result<Map<String, Object>> response = aiGradeClient.grade(question.getUserId(), body);
        if (response == null || response.getCode() != 0 || response.getData() == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR,
                    response == null ? "AI 判分失败" : "AI 判分失败：" + response.getMessage());
        }

        Map<String, Object> result = new HashMap<>(response.getData());
        result.put("questionId", question.getId());
        result.put("type", question.getType());
        result.put("reference", reference.toString());
        return result;
    }

    private Question findOwned(Long questionId) {
        Long userId = UserContext.requireUserId();

        Question question = questionMapper.selectById(questionId);
        if (question == null || question.getDeleted() == 1 || !userId.equals(question.getUserId())
                || !"ACCEPTED".equals(question.getReviewStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在或未通过审核");
        }
        return question;
    }
}

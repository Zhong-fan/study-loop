package com.studyloop.practice.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.PageResult;
import com.studyloop.practice.dto.QuestionCreateRequest;
import com.studyloop.practice.dto.QuestionUpdateRequest;
import com.studyloop.practice.entity.Attempt;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.entity.QuestionKnowledge;
import com.studyloop.practice.entity.QuestionRubric;
import com.studyloop.practice.mapper.AttemptMapper;
import com.studyloop.practice.mapper.QuestionKnowledgeMapper;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.mapper.QuestionRubricMapper;
import com.studyloop.practice.service.QuestionService;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.vo.QuestionVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 题目业务实现。
 * <p>
 * 保存前按题型校验选项和答案，否则脏数据会一直留到判分时才炸。
 * 题目的复习排期由 insight 的 mastery 负责，这里不再维护复习卡。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class QuestionServiceImpl implements QuestionService {

    private static final List<String> TYPES = Arrays.asList(
            "SINGLE", "MULTIPLE", "JUDGE", "BLANK", "SUBJECTIVE", "CODE", "COMPOSITE", "IMAGE"
    );

    private final QuestionMapper questionMapper;
    private final AttemptMapper attemptMapper;
    private final QuestionKnowledgeMapper questionKnowledgeMapper;
    private final QuestionRubricMapper questionRubricMapper;

    public QuestionServiceImpl(QuestionMapper questionMapper,
                               AttemptMapper attemptMapper,
                               QuestionKnowledgeMapper questionKnowledgeMapper,
                               QuestionRubricMapper questionRubricMapper) {
        this.questionMapper = questionMapper;
        this.attemptMapper = attemptMapper;
        this.questionKnowledgeMapper = questionKnowledgeMapper;
        this.questionRubricMapper = questionRubricMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public Long create(QuestionCreateRequest request) {
        Long userId = UserContext.requireContentOwnerId();
        validateForSave(request);
        ensureStemUnique(userId, request.getCourseId(), request.getStem(), null);

        Question question = new Question();
        question.setUserId(userId);
        question.setCourseId(request.getCourseId());
        question.setChapterId(request.getChapterId());
        question.setKnowledgeId(request.getKnowledgeId());
        question.setMaterialId(request.getMaterialId());
        question.setPageNo(request.getPageNo());
        question.setQuote(request.getQuote());
        question.setType(request.getType());
        question.setBloom("UNDERSTAND");
        question.setReviewStatus("ACCEPTED");
        question.setStem(request.getStem().trim());
        question.setOptions(JsonConverter.toJson(request.getOptions()));
        question.setAnswer(JsonConverter.toJson(request.getAnswer()));
        question.setAnalysis(request.getAnalysis());
        question.setDifficulty(request.getDifficulty() == null ? 3 : request.getDifficulty());
        question.setStatus(0);
        question.setCreatedAt(LocalDateTime.now());
        question.setUpdatedAt(LocalDateTime.now());
        question.setDeleted(0);
        questionMapper.insert(question);

        // 手工建题也写一条主知识点关联，保证"题目↔知识点"只有一处真相
        if (question.getKnowledgeId() != null) {
            QuestionKnowledge link = new QuestionKnowledge();
            link.setQuestionId(question.getId());
            link.setKnowledgeId(question.getKnowledgeId());
            link.setRole("PRIMARY");
            link.setWeight(1.0);
            questionKnowledgeMapper.insert(link);
        }

        return question.getId();
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void update(Long id, QuestionUpdateRequest request) {
        Question question = findOwnedQuestion(id);
        validate(request.getType(), request.getOptions(), request.getAnswer());
        ensureStemUnique(question.getUserId(), question.getCourseId(), request.getStem(), id);

        question.setChapterId(request.getChapterId());
        question.setType(request.getType());
        question.setStem(request.getStem().trim());
        question.setOptions(JsonConverter.toJson(request.getOptions()));
        question.setAnswer(JsonConverter.toJson(request.getAnswer()));
        question.setAnalysis(request.getAnalysis());
        if (request.getDifficulty() != null) {
            question.setDifficulty(request.getDifficulty());
        }
        // 主知识点变了，关联表要跟着换，否则统计和待练会指到旧知识点
        Long oldKnowledgeId = question.getKnowledgeId();
        if (request.getKnowledgeId() != null && !request.getKnowledgeId().equals(oldKnowledgeId)) {
            question.setKnowledgeId(request.getKnowledgeId());
            if (oldKnowledgeId != null) {
                questionKnowledgeMapper.delete(new QueryWrapper<QuestionKnowledge>()
                        .eq("question_id", id)
                        .eq("knowledge_id", oldKnowledgeId));
            }
            QuestionKnowledge link = new QuestionKnowledge();
            link.setQuestionId(id);
            link.setKnowledgeId(request.getKnowledgeId());
            link.setRole("PRIMARY");
            link.setWeight(1.0);
            questionKnowledgeMapper.insert(link);
        }

        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(question);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    // [注解] @Transactional：声明式事务：Spring 在 Service 方法外层创建代理，进入时开启事务、正常返回提交、运行时异常回滚；它保护数据库写入的一致性，范围不放宽到 Controller 或远程 Feign 调用，避免长事务。
    @Transactional
    public void delete(Long id) {
        Question question = findOwnedQuestion(id);
        question.setDeleted(1);
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(question);

        // 题目软删，但关联和评分点直接清掉：留着会让统计和预测卷读到"孤儿"
        questionKnowledgeMapper.delete(new QueryWrapper<QuestionKnowledge>().eq("question_id", id));
        questionRubricMapper.delete(new QueryWrapper<QuestionRubric>().eq("question_id", id));
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<QuestionVO> wrongBook(Long courseId, Long chapterId, java.time.LocalDate date, Long knowledgeId) {
        // 作答数据属于当前用户，不能跟随管理员内容模式的目标用户
        Long userId = UserContext.requireUserId();
        List<Question> questions = questionMapper.selectWrongBook(userId, courseId, chapterId, date, knowledgeId,
                null, null, null);
        return toWrongBookVOs(questions, userId);
    }

    private List<QuestionVO> toWrongBookVOs(List<Question> questions, Long userId) {
        List<QuestionVO> result = new ArrayList<>();
        if (questions.isEmpty()) return result;
        List<Long> ids = questions.stream().map(Question::getId).toList();
        // 批量拉一次错误作答，避免逐题查两次 attempt 的 N+1
        List<Attempt> attempts = attemptMapper.selectList(new LambdaQueryWrapper<Attempt>()
                .eq(Attempt::getUserId, userId)
                .in(Attempt::getQuestionId, ids)
                .lt(Attempt::getScore, 1.0)
                .orderByDesc(Attempt::getAnsweredAt).orderByDesc(Attempt::getId));
        Map<Long, Attempt> latest = new HashMap<>();
        Map<Long, Long> counts = new HashMap<>();
        for (Attempt attempt : attempts) {
            latest.putIfAbsent(attempt.getQuestionId(), attempt);
            counts.merge(attempt.getQuestionId(), 1L, Long::sum);
        }
        for (Question question : questions) {
            QuestionVO vo = toVO(question);
            Attempt lastWrong = latest.get(question.getId());
            if (lastWrong != null) {
                vo.setLastUserAnswer(JsonConverter.toList(lastWrong.getUserAnswer()));
                vo.setLastWrongAt(lastWrong.getAnsweredAt());
            }
            vo.setWrongCount(counts.getOrDefault(question.getId(), 0L));
            result.add(vo);
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public PageResult<QuestionVO> wrongBookPage(long pageNo, long pageSize, Long courseId, Long chapterId,
                                                LocalDate date, Long knowledgeId, String type) {
        Long userId = UserContext.requireUserId();
        long total = questionMapper.countWrongBook(userId, courseId, chapterId, date, knowledgeId, type);
        int limit = (int) pageSize;
        int offset = (int) ((pageNo - 1) * pageSize);
        List<Question> questions = questionMapper.selectWrongBook(userId, courseId, chapterId, date, knowledgeId,
                type, limit, offset);
        return PageResult.of(total, pageNo, pageSize, toWrongBookVOs(questions, userId));
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void review(Long id, String status) {
        String normalized = status == null ? "" : status.toUpperCase();
        if (!java.util.Set.of("ACCEPTED", "REJECTED", "PENDING").contains(normalized)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审核状态只能是 ACCEPTED / REJECTED / PENDING");
        }
        Question question = findOwnedQuestion(id);
        question.setReviewStatus(normalized);
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(question);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public QuestionVO get(Long id) {
        // 只允许所有者读取；待审题也要能打开编辑，是否可作答由 ReviewService 控制
        return toVO(findOwnedQuestion(id));
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public PageResult<QuestionVO> page(long pageNo, long pageSize, Long courseId, String type, Integer status,
                                      String reviewStatus, Long knowledgeId) {
        Long userId = UserContext.requireContentOwnerId();

        QueryWrapper<Question> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("deleted", 0);
        if (courseId != null) {
            wrapper.eq("course_id", courseId);
        }
        if (type != null && !type.isBlank()) {
            wrapper.eq("type", type);
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        if (reviewStatus != null && !reviewStatus.isBlank()) {
            wrapper.eq("review_status", reviewStatus);
        }
        if (knowledgeId != null) {
            wrapper.and(w -> w.eq("knowledge_id", knowledgeId).or().inSql("id",
                    "SELECT question_id FROM question_knowledge WHERE knowledge_id = " + knowledgeId));
        }
        wrapper.orderByDesc("created_at");

        Page<Question> result = questionMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);

        List<QuestionVO> records = new ArrayList<>();
        for (Question question : result.getRecords()) {
            records.add(toVO(question));
        }
        return PageResult.of(result.getTotal(), pageNo, pageSize, records);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void validateForSave(QuestionCreateRequest request) {
        if (request.getStem() == null || request.getStem().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "题干不能为空");
        }
        if (request.getDifficulty() != null
                && (request.getDifficulty() < 1 || request.getDifficulty() > 5)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "难度范围 1-5");
        }
        validate(request.getType(), request.getOptions(), request.getAnswer());
    }

    /**
     * 按题型校验。规则集中在这里，以后加题型只改这一个方法。
     */
    private void validate(String type, List<String> options, List<String> answer) {
        if (!TYPES.contains(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "未知题型：" + type);
        }
        if (answer == null || answer.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "答案不能为空");
        }

        boolean choice = "SINGLE".equals(type) || "MULTIPLE".equals(type);
        if (choice) {
            if (options == null || options.size() < 2) {
                throw new BizException(ErrorCode.PARAM_ERROR, "选择题至少要有 2 个选项");
            }
            for (String item : answer) {
                int index = letterToIndex(item);
                if (index < 0 || index >= options.size()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "答案 " + item + " 不在选项范围内");
                }
            }
        }
        if ("SINGLE".equals(type) && answer.size() != 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单选题只能有一个答案");
        }
        if ("MULTIPLE".equals(type) && answer.size() < 2) {
            throw new BizException(ErrorCode.PARAM_ERROR, "多选题至少要选两个答案");
        }
    }

    /** "A" -> 0, "B" -> 1；不是合法字母返回 -1 */
    private int letterToIndex(String letter) {
        if (letter == null || letter.length() != 1) {
            return -1;
        }
        char c = Character.toUpperCase(letter.charAt(0));
        if (c < 'A' || c > 'F') {
            return -1;
        }
        return c - 'A';
    }

    private Question findOwnedQuestion(Long id) {
        Long userId = UserContext.requireContentOwnerId();

        Question question = questionMapper.selectById(id);
        if (question == null || question.getDeleted() == 1 || !userId.equals(question.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        return question;
    }

    private void ensureStemUnique(Long userId, Long courseId, String stem, Long excludeId) {
        String key = normalizeStem(stem);
        if (key.isEmpty()) {
            return;
        }
        List<Question> existing = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getUserId, userId)
                .eq(Question::getCourseId, courseId)
                .eq(Question::getDeleted, 0));
        for (Question q : existing) {
            if (excludeId != null && excludeId.equals(q.getId())) {
                continue;
            }
            if (key.equals(normalizeStem(q.getStem()))) {
                throw new BizException(ErrorCode.PARAM_ERROR, "题库里已有相同或近似题干");
            }
        }
    }

    private String normalizeStem(String stem) {
        return stem == null ? "" : stem.replaceAll("[\\p{P}\\s]", "").toLowerCase();
    }

    private QuestionVO toVO(Question question) {
        QuestionVO vo = new QuestionVO();
        vo.setId(question.getId());
        vo.setCourseId(question.getCourseId());
        vo.setChapterId(question.getChapterId());
        vo.setKnowledgeId(question.getKnowledgeId());
        vo.setChainId(question.getChainId());
        vo.setChainName(question.getChainName());
        vo.setMaterialId(question.getMaterialId());
        vo.setSourceExamItemId(question.getSourceExamItemId());
        vo.setPageNo(question.getPageNo());
        vo.setQuote(question.getQuote());
        vo.setType(question.getType());
        vo.setBloom(question.getBloom());
        vo.setReviewStatus(question.getReviewStatus());
        vo.setStem(question.getStem());
        vo.setOptions(JsonConverter.toList(question.getOptions()));
        vo.setAnswer(JsonConverter.toList(question.getAnswer()));
        vo.setAnalysis(question.getAnalysis());
        vo.setDifficulty(question.getDifficulty());
        vo.setStatus(question.getStatus());
        vo.setCreatedAt(question.getCreatedAt());
        return vo;
    }
}

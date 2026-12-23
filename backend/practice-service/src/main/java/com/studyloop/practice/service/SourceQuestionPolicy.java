package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.Result;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.entity.Question;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自动组卷的来源资格。
 * <p>
 * 只有两类题可以进入预测卷、随机自测和按考核方案模拟卷：
 * 1. 当前老师提供资料下生成的题（按 material_id 判断）；
 * 2. 真实考题导入生成的原题（按 source_exam_item_id 判断）。
 * 自己找的/来源待确认资料中的旧题不参与自动组卷；是否保留在历史题库不是这里决定的。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class SourceQuestionPolicy {

    private final ContentKnowledgeClient knowledgeClient;

    public SourceQuestionPolicy(ContentKnowledgeClient knowledgeClient) {
        this.knowledgeClient = knowledgeClient;
    }

    public CourseSourceScope resolve(Long userId, Long courseId) {
        Result<Map<String, Object>> response;
        try {
            response = knowledgeClient.teacherScope(userId, courseId);
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "读取老师资料范围失败，请稍后重试");
        }
        if (response == null || response.getCode() != 0 || response.getData() == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "读取老师资料范围失败，请稍后重试");
        }
        Map<String, Object> data = response.getData();
        Set<Long> teacherMaterialIds = longSet(data.get("teacherMaterialIds"));
        List<Long> teacherKnowledgeIds = longList(data.get("priorityKnowledgeIds"));
        if (teacherKnowledgeIds.isEmpty()) {
            teacherKnowledgeIds = longList(data.get("knowledgeIds"));
        }
        return new CourseSourceScope(
                Boolean.TRUE.equals(data.get("hasTeacherScope")),
                teacherMaterialIds,
                teacherKnowledgeIds,
                longSet(data.get("outlineKnowledgeIds")),
                longSet(data.get("assignmentKnowledgeIds"))
        );
    }

    /** 给 MyBatis-Plus 查询加来源过滤，避免把未确认来源的旧题抽进自动组卷。 */
    public void applyEligibility(QueryWrapper<Question> wrapper, CourseSourceScope scope) {
        if (scope.teacherMaterialIds().isEmpty()) {
            wrapper.isNotNull("source_exam_item_id");
            return;
        }
        wrapper.and(w -> w.in("material_id", scope.teacherMaterialIds())
                .or()
                .isNotNull("source_exam_item_id"));
    }

    public boolean eligible(Question question, CourseSourceScope scope) {
        if (question == null) {
            return false;
        }
        return (question.getMaterialId() != null && scope.teacherMaterialIds().contains(question.getMaterialId()))
                || question.getSourceExamItemId() != null;
    }

    private Set<Long> longSet(Object raw) {
        return new LinkedHashSet<>(longList(raw));
    }

    private List<Long> longList(Object raw) {
        List<Long> result = new ArrayList<>();
        if (raw instanceof Collection<?> collection) {
            for (Object item : collection) {
                Long value = longValue(item);
                if (value != null && !result.contains(value)) {
                    result.add(value);
                }
            }
        }
        return result;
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

    public record CourseSourceScope(
            boolean hasTeacherScope,
            Set<Long> teacherMaterialIds,
            List<Long> teacherKnowledgeIds,
            Set<Long> outlineKnowledgeIds,
            Set<Long> assignmentKnowledgeIds
    ) {
        public boolean hasTeacherKnowledge() {
            return !teacherKnowledgeIds.isEmpty();
        }
    }
}

package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.client.AiAssessmentClient;
import com.studyloop.content.entity.Course;
import com.studyloop.content.entity.CourseAssessment;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.CourseAssessmentMapper;
import com.studyloop.content.mapper.CourseMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 课程考核方案：优先从课件抽，抽不到落默认值。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class CourseAssessmentService {

    private static final String DEFAULT_SCHEME = """
            {
              "finalExamWeight": 60,
              "components": [
                {"name":"平时参与","weight":20,"type":"USUAL"},
                {"name":"实验/练习","weight":20,"type":"LAB"},
                {"name":"期末考核","weight":60,"type":"FINAL"}
              ],
              "finalExam": {
                "format":"闭卷",
                "durationMinutes":120,
                "questionTypes":[
                  {"type":"SINGLE","count":20,"score":2},
                  {"type":"MULTIPLE","count":10,"score":3},
                  {"type":"JUDGE","count":10,"score":1},
                  {"type":"SHORT","count":2,"score":10}
                ]
              },
              "sourceType":"DEFAULT"
            }
            """;

    private final CourseAssessmentMapper assessmentMapper;
    private final CourseMapper courseMapper;
    private final MaterialPageMapper pageMapper;
    private final AiAssessmentClient aiClient;
    private final ObjectMapper objectMapper;

    public CourseAssessmentService(CourseAssessmentMapper assessmentMapper, CourseMapper courseMapper,
                                   MaterialPageMapper pageMapper, AiAssessmentClient aiClient,
                                   ObjectMapper objectMapper) {
        this.assessmentMapper = assessmentMapper;
        this.courseMapper = courseMapper;
        this.pageMapper = pageMapper;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> get(Long courseId) {
        checkCourse(courseId);
        CourseAssessment entity = assessmentMapper.selectOne(
                new LambdaQueryWrapper<CourseAssessment>().eq(CourseAssessment::getCourseId, courseId));
        if (entity == null) {
            return parse(DEFAULT_SCHEME);
        }
        Map<String, Object> result = parse(entity.getSchemeJson());
        result.put("sourceType", entity.getSourceType());
        result.put("sourcePage", entity.getSourcePage());
        result.put("sourceMaterialId", entity.getSourceMaterialId());
        result.put("quote", entity.getQuote());
        result.put("confidence", entity.getConfidence());
        return result;
    }

    public Map<String, Object> extract(Long courseId, Long materialId) {
        checkCourse(courseId);
        Long userId = UserContext.requireContentOwnerId();

        List<MaterialPage> pages = pageMapper.selectList(new LambdaQueryWrapper<MaterialPage>()
                .eq(MaterialPage::getMaterialId, materialId)
                .eq(MaterialPage::getUserId, userId)
                .orderByAsc(MaterialPage::getPageNo));
        List<MaterialPage> relevant = pages.stream()
                .filter(p -> p.getContent() != null && p.getContent().matches("(?s).*(考核|成绩|占比|期末|平时|实验).*"))
                .toList();
        if (relevant.isEmpty()) {
            relevant = pages.stream().filter(p -> p.getContent() != null && !p.getContent().isBlank()).limit(6).toList();
        }
        if (relevant.isEmpty()) {
            return saveDefault(courseId, userId);
        }

        List<Map<String, Object>> payloadPages = new ArrayList<>();
        for (MaterialPage page : relevant) {
            Map<String, Object> item = new HashMap<>();
            item.put("page", page.getPageNo());
            item.put("text", page.getContent());
            payloadPages.add(item);
        }
        Map<String, Object> body = new HashMap<>();
        body.put("materialId", materialId);
        body.put("pages", payloadPages);

        JsonNode node;
        try {
            node = aiClient.extract(userId, body).getData();
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "考核方案抽取失败：" + e.getMessage());
        }
        if (node == null || !node.path("found").asBoolean(false)) {
            return saveDefault(courseId, userId);
        }

        // 权重不合法就不用 AI 结果，避免把错误方案带进组卷
        int sum = 0;
        for (JsonNode item : node.path("components")) {
            sum += item.path("weight").asInt(0);
        }
        if (sum != 100) {
            return saveDefault(courseId, userId);
        }

        JsonNode evidence = node.path("evidence");
        CourseAssessment entity = assessmentMapper.selectOne(
                new LambdaQueryWrapper<CourseAssessment>().eq(CourseAssessment::getCourseId, courseId));
        if (entity == null) {
            entity = new CourseAssessment();
            entity.setCourseId(courseId);
            entity.setUserId(userId);
            entity.setCreatedAt(LocalDateTime.now());
        }
        entity.setSchemeJson(node.toString());
        entity.setSourceType("PPT");
        entity.setSourceMaterialId(materialId);
        entity.setSourcePage(evidence.path("page").isInt() ? evidence.path("page").asInt() : null);
        entity.setQuote(evidence.path("quote").asText(null));
        entity.setConfidence(BigDecimal.valueOf(node.path("confidence").asDouble(0.8)));
        entity.setUpdatedAt(LocalDateTime.now());
        if (entity.getId() == null) {
            assessmentMapper.insert(entity);
        } else {
            assessmentMapper.updateById(entity);
        }

        Map<String, Object> result = parse(node.toString());
        result.put("sourceType", "PPT");
        result.put("sourcePage", entity.getSourcePage());
        result.put("sourceMaterialId", materialId);
        result.put("quote", entity.getQuote());
        result.put("confidence", entity.getConfidence());
        return result;
    }

    private Map<String, Object> saveDefault(Long courseId, Long userId) {
        CourseAssessment entity = assessmentMapper.selectOne(
                new LambdaQueryWrapper<CourseAssessment>().eq(CourseAssessment::getCourseId, courseId));
        if (entity == null) {
            entity = new CourseAssessment();
            entity.setCourseId(courseId);
            entity.setUserId(userId);
            entity.setSchemeJson(DEFAULT_SCHEME);
            entity.setSourceType("DEFAULT");
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            assessmentMapper.insert(entity);
        }
        return parse(DEFAULT_SCHEME);
    }

    private Map<String, Object> parse(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            // [注解] @SuppressWarnings：编译期警告抑制：告诉 javac 已确认此处的类型转换安全；运行时没有额外检查，不能替代业务校验。
            @SuppressWarnings("unchecked")
            Map<String, Object> map = objectMapper.convertValue(node, Map.class);
            return map;
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "考核方案 JSON 解析失败");
        }
    }

    private Course checkCourse(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();
        Course course = courseMapper.selectById(courseId);
        if (course == null || Integer.valueOf(1).equals(course.getDeleted()) || !userId.equals(course.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }
}

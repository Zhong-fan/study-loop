package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 试卷详情。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class QuizDetailVO {

    private Long id;
    private String title;
    private Integer status;
    private Double totalScore;
    private Integer durationMinutes;
    /** 蓝图目标分；老卷子为空 */
    private Double requestedTotalScore;
    private Integer requestedQuestionCount;
    /** 蓝图缺口说明；没有缺口时为空 */
    private String blueprintMessage;
    /** 老师范围知识点覆盖（按当前来源范围统计） */
    private Integer teacherKnowledgeCount;
    private Integer coveredTeacherKnowledgeCount;
    private Double teacherCoverage;
    /** 大纲/教学大纲知识点覆盖 */
    private Integer outlineKnowledgeCount;
    private Integer coveredOutlineKnowledgeCount;
    private Double outlineCoverage;
    /** 课程知识点总数 */
    private Integer knowledgeCount;
    /** 本卷覆盖的知识点数 */
    private Integer coveredKnowledgeCount;
    /** 覆盖率，百分数 */
    private Double coverage;
    /** 知识串覆盖率（主口径） */
    private Integer chainCount;
    private Integer coveredChainCount;
    private Double chainCoverage;
    private Map<String, Integer> typeDistribution;
    private Map<Integer, Integer> difficultyDistribution;
    private List<QuizQuestionVO> questions;
}

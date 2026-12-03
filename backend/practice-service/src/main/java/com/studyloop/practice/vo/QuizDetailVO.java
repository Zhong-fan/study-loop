package com.studyloop.practice.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 试卷详情。
 */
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
    /** 课程知识点总数 */
    private Integer knowledgeCount;
    /** 本卷覆盖的知识点数 */
    private Integer coveredKnowledgeCount;
    /** 覆盖率，百分数 */
    private Double coverage;
    private Map<String, Integer> typeDistribution;
    private Map<Integer, Integer> difficultyDistribution;
    private List<QuizQuestionVO> questions;
}

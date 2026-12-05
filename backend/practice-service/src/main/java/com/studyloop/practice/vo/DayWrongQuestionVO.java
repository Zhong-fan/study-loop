package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 某天做错的一道题。
 * <p>
 * 同一天同一道题可能错多次，接口只返回当天最近一次作答。
 */
@Data
public class DayWrongQuestionVO {

    private Long questionId;

    private Long courseId;

    private Long chapterId;

    private Long knowledgeId;

    private String type;

    private String stem;

    /** 该次作答得分，0~1 */
    private Double score;

    private LocalDateTime answeredAt;
}

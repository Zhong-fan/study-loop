package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 某一天的复习明细：当天汇总 + 当天做错的题。
 */
@Data
public class DayDetailVO {

    private LocalDate statDate;

    private long reviewCount;

    private long correctCount;

    private long wrongCount;

    private List<DayWrongQuestionVO> wrongQuestions;
}

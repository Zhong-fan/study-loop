package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 某一天的学习汇总 + 当天做错的题。 */
@Data
public class DailyStatsVO {

    private LocalDate date;
    private long reviewCount;
    private long correctCount;
    private long wrongCount;
    private double accuracy;
    private List<DailyWrongVO> wrongQuestions = new ArrayList<>();
}

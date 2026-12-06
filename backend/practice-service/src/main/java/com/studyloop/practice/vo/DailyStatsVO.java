package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 某一天的学习汇总 + 当天全部作答（用于弹窗汇总和题目展开）。 */
@Data
public class DailyStatsVO {

    private LocalDate date;
    private long reviewCount;
    private long correctCount;
    private long wrongCount;
    private double accuracy;
    private long totalCostMs;
    private List<DailyQuestionVO> questions = new ArrayList<>();
}

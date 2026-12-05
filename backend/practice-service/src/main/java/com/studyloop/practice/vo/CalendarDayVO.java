package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;

/** 日历上的一天：只返回有作答的日期。 */
@Data
public class CalendarDayVO {

    private LocalDate date;
    private long reviewCount;
    private long correctCount;
    private long wrongCount;
}

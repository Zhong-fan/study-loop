package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;

/** 日历上的一天：只返回有作答的日期。 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class CalendarDayVO {

    private LocalDate date;
    private long reviewCount;
    private long correctCount;
    private long wrongCount;
}

package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDate;

/**
 * 趋势图上的一个点。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class TrendPointVO {

    private LocalDate statDate;

    private long reviewCount;

    private long correctCount;

    /** 正确率，0~1 */
    private double accuracy;
}

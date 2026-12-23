package com.studyloop.practice.vo;

import lombok.Data;

/**
 * 统计首页的数字。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class StatsOverviewVO {

    /** 题目总数 */
    private long totalQuestions;

    /** 已掌握（间隔 ≥ 30 天） */
    private long masteredQuestions;

    /** 今天到期该复习的卡 */
    private long dueToday;

    /** 今天已经复习了几次 */
    private long reviewedToday;

    /** 连续复习天数 */
    private int streakDays;

    /** 累计复习次数 */
    private long totalReviews;
}

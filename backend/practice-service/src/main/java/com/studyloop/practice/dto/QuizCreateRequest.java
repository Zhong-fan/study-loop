package com.studyloop.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 组卷请求。
 * <p>
 * 不传 blueprint 时按题量随机抽，兼容原来的快速自测；
 * 传 blueprint 时按题型/数量/分值组卷，总分由蓝图决定。
 */
@Data
public class QuizCreateRequest {

    @NotNull(message = "请选择课程")
    private Long courseId;

    /** 快速模式的题量；蓝图模式可空 */
    @Min(value = 1, message = "至少 1 道题")
    @Max(value = 50, message = "最多 50 道题")
    private Integer count;

    private String title;

    private Blueprint blueprint;

    @Data
    public static class Blueprint {

        private Double totalScore;

        private Integer durationMinutes;

        private List<Item> items;
    }

    @Data
    public static class Item {

        /** SINGLE / MULTIPLE / JUDGE / BLANK */
        private String type;

        private Integer count;

        private Double score;
    }
}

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
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class QuizCreateRequest {

    // [注解] @NotNull：Jakarta Bean Validation：字段不能为 null（空字符串或空集合仍可能通过）；和 @Valid 一起在接口边界拒绝缺失值。
    @NotNull(message = "请选择课程")
    private Long courseId;

    /** 快速模式的题量；蓝图模式可空 */
    // [注解] @Min：Jakarta Bean Validation：数值下界约束；配合 @Valid 在接口边界拒绝低于业务范围的值，错误由全局异常处理统一返回。
    @Min(value = 1, message = "至少 1 道题")
    // [注解] @Max：Jakarta Bean Validation：数值上界约束；配合 @Valid 在接口边界拒绝超出业务范围的值，避免异常数据进入 Service 和数据库。
    @Max(value = 50, message = "最多 50 道题")
    private Integer count;

    private String title;

    /** 指定题目组卷（预测题/真题），为空时随机抽题 */
    private List<Long> questionIds;

    private Blueprint blueprint;

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class Blueprint {

        private Double totalScore;

        private Integer durationMinutes;

        private List<Item> items;
    }

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class Item {

        /** SINGLE / MULTIPLE / JUDGE / BLANK */
        private String type;

        private Integer count;

        private Double score;
    }
}

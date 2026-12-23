package com.studyloop.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 自评（主观题 / 图片题 / 手动复习）。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class RateRequest {

    // [注解] @NotNull：Jakarta Bean Validation：字段不能为 null（空字符串或空集合仍可能通过）；和 @Valid 一起在接口边界拒绝缺失值。
    @NotNull(message = "请选择评分")
    // [注解] @Min：Jakarta Bean Validation：数值下界约束；配合 @Valid 在接口边界拒绝低于业务范围的值，错误由全局异常处理统一返回。
    @Min(value = 0, message = "评分只能是 0、1、2")
    // [注解] @Max：Jakarta Bean Validation：数值上界约束；配合 @Valid 在接口边界拒绝超出业务范围的值，避免异常数据进入 Service 和数据库。
    @Max(value = 2, message = "评分只能是 0、1、2")
    private Integer rating;

    private Long costMs;

    /** 主观题/自评作答文本（JSON 数组字符串），写入 attempt 供错题本展示 */
    private String userAnswer;
}

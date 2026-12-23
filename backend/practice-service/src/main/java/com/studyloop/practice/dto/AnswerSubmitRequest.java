package com.studyloop.practice.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 提交作答（客观题）。
 * <p>
 * costMs 用来算答题耗时，前端可以不传。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class AnswerSubmitRequest {

    // [注解] @NotEmpty：Jakarta Bean Validation：值不能为 null 且长度/元素数量大于 0（纯空白字符串仍可能通过）；由 @Valid 触发，阻止空输入进入 Service。
    @NotEmpty(message = "请先作答")
    private List<String> answer;

    private Long costMs;
}

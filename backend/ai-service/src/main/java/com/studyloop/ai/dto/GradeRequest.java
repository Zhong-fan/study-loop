package com.studyloop.ai.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class GradeRequest {

    private Long knowledgeId;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "题干不能为空")
    private String stem;

    /** 参考答案或评分要点 */
    private String reference;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "作答内容不能为空")
    private String answer;
}

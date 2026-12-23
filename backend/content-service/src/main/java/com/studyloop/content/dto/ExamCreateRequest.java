package com.studyloop.content.dto;

import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class ExamCreateRequest {

    private Long courseId;

    private String title;

    private String sourceKind;

    private Integer examYear;

    private String school;

    private Long materialId;
}

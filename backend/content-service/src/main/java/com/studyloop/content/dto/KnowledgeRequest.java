package com.studyloop.content.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class KnowledgeRequest {

    // [注解] @NotNull：Jakarta Bean Validation：字段不能为 null（空字符串或空集合仍可能通过）；和 @Valid 一起在接口边界拒绝缺失值。
    @NotNull(message = "必须指定所属章")
    private Long chapterId;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "知识点名称不能为空")
    private String name;

    private String type;

    // [注解] @Min：Jakarta Bean Validation：数值下界约束；配合 @Valid 在接口边界拒绝低于业务范围的值，错误由全局异常处理统一返回。
    @Min(value = 1, message = "重要度 1-5")
    // [注解] @Max：Jakarta Bean Validation：数值上界约束；配合 @Valid 在接口边界拒绝超出业务范围的值，避免异常数据进入 Service 和数据库。
    @Max(value = 5, message = "重要度 1-5")
    private Integer importance;

    private Integer pageNo;

    private Long materialId;
}

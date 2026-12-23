package com.studyloop.content.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建课程的请求体。
 * <p>
 * DTO 和 Entity 分开写，是为了防止前端多传一个 userId 就把课程挂到别人名下。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class CourseCreateRequest {

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "课程名称不能为空")
    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 50, message = "课程名称不能超过 50 个字")
    private String name;

    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 20, message = "课程简称不能超过 20 个字")
    private String shortName;

    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 200, message = "课程简介不能超过 200 个字")
    private String description;

    private String color;
}

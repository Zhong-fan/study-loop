package com.studyloop.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class RegisterRequest {

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "用户名不能为空")
    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(min = 3, max = 20, message = "用户名长度要在 3 到 20 之间")
    // [注解] @Pattern：Jakarta Bean Validation：按正则约束字符串格式；配合 @Valid 在入参边界完成格式检查，Service 不必重复做协议级解析。
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
            message = "用户名 3-20 位，字母开头，只能包含字母、数字、下划线")
    private String username;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "密码不能为空")
    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(min = 8, max = 32, message = "密码长度要在 8 到 32 之间")
    // [注解] @Pattern：Jakarta Bean Validation：按正则约束字符串格式；配合 @Valid 在入参边界完成格式检查，Service 不必重复做协议级解析。
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,32}$",
            message = "密码至少 8 位，且同时包含字母和数字")
    private String password;

    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 20, message = "昵称不能超过 20 个字")
    private String nickname;
}

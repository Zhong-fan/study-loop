package com.studyloop.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 修改题目。
 * <p>
 * 不允许改 courseId：题目已经生成了复习卡，
 * 换课程会让"按课程统计"和卡片归属对不上。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class QuestionUpdateRequest {

    private Long chapterId;

    /** 主知识点；传了且发生变化时会同步关联表 */
    private Long knowledgeId;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "题型不能为空")
    private String type;

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "题干不能为空")
    private String stem;

    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 6, message = "最多 6 个选项")
    private List<String> options;

    // [注解] @NotEmpty：Jakarta Bean Validation：值不能为 null 且长度/元素数量大于 0（纯空白字符串仍可能通过）；由 @Valid 触发，阻止空输入进入 Service。
    @NotEmpty(message = "答案不能为空")
    private List<String> answer;

    private String analysis;

    // [注解] @Min：Jakarta Bean Validation：数值下界约束；配合 @Valid 在接口边界拒绝低于业务范围的值，错误由全局异常处理统一返回。
    @Min(value = 1, message = "难度范围 1-5")
    // [注解] @Max：Jakarta Bean Validation：数值上界约束；配合 @Valid 在接口边界拒绝超出业务范围的值，避免异常数据进入 Service 和数据库。
    @Max(value = 5, message = "难度范围 1-5")
    private Integer difficulty;
}

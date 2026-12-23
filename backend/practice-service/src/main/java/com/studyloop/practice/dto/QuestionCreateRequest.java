package com.studyloop.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 新建题目。
 * <p>
 * options 里只放选项内容，不加 "A." 前缀，序号由前端按下标渲染；
 * answer 存字母（"A"、"C"），和 options 的下标对应。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class QuestionCreateRequest {

    // [注解] @NotNull：Jakarta Bean Validation：字段不能为 null（空字符串或空集合仍可能通过）；和 @Valid 一起在接口边界拒绝缺失值。
    @NotNull(message = "必须选择课程")
    private Long courseId;

    private Long chapterId;

    /** 归属知识点 */
    private Long knowledgeId;

    /** 来源资料，从"划词出题"进来时会带上 */
    private Long materialId;

    private Integer pageNo;

    /** 选中出题的原文片段 */
    private String quote;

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

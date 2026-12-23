package com.studyloop.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class DraftGenerateRequest {

    /** SINGLE / MULTIPLE / JUDGE / BLANK / SUBJECTIVE / COMPOSITE */
    private String type = "SINGLE";

    // [注解] @Min：Jakarta Bean Validation：数值下界约束；配合 @Valid 在接口边界拒绝低于业务范围的值，错误由全局异常处理统一返回。
    @Min(1)
    // [注解] @Max：Jakarta Bean Validation：数值上界约束；配合 @Valid 在接口边界拒绝超出业务范围的值，避免异常数据进入 Service 和数据库。
    @Max(5)
    private Integer count = 1;

    private Long materialId;

    /** 目标认知层级，逗号分隔；不传则默认覆盖识记/理解/应用 */
    private String bloomTarget;

    // [注解] @NotEmpty：Jakarta Bean Validation：值不能为 null 且长度/元素数量大于 0（纯空白字符串仍可能通过）；由 @Valid 触发，阻止空输入进入 Service。
    @NotEmpty(message = "至少给一个知识点")
    private List<KnowledgeRef> knowledge;

    /** 可选：知识点在原文里的证据，用来让题目有依据 */
    private List<EvidenceRef> evidence;

    /** 本知识点所属章节/页的完整原文，出题必须带；不能只给 quote */
    private String sourceContext;

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class KnowledgeRef {
        private Long id;
        private String name;
    }

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class EvidenceRef {
        private Long knowledgeId;
        private Integer page;
        private String quote;
        private String signal;
        private String pageText;
    }
}

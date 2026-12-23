package com.studyloop.ai.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class KnowledgeExtractRequest {

    /** 资料 id，会原样写进证据，防止模型瞎编 */
    private Long materialId;

    // [注解] @NotEmpty：Jakarta Bean Validation：值不能为 null 且长度/元素数量大于 0（纯空白字符串仍可能通过）；由 @Valid 触发，阻止空输入进入 Service。
    @NotEmpty(message = "页面内容不能为空")
    private List<PageText> pages;

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class PageText {
        private Integer page;
        private String text;
    }
}

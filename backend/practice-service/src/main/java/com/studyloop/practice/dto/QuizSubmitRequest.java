package com.studyloop.practice.dto;

import lombok.Data;

import java.util.List;

/**
 * 交卷请求：把每道题的作答一次性提交。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class QuizSubmitRequest {

    private List<Item> answers;

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class Item {
        private Long questionId;
        private List<String> answer;
    }
}

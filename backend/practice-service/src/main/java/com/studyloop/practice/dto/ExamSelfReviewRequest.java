package com.studyloop.practice.dto;

import lombok.Data;
import java.util.Map;

/** 真题简答题自评：itemId -> 2=答对 / 0=答错；answers 保存用户作答文本。 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class ExamSelfReviewRequest {
    private Long courseId;
    private Map<Long, Integer> ratings;
    private Map<Long, String> answers;
}

package com.studyloop.practice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

import java.util.List;

/**
 * 保存 AI 出的题目草稿。
 * 字段和 ai-service 的 question-draft 契约一一对应，
 * 前端原样透传即可，不用理解内部结构。
 * <p>
 * AI 返回的是 snake_case，前端也可能传 camelCase，两种都收。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class QuestionDraftRequest {

    private String type;
    private String stem;
    private List<String> options;
    private List<String> answer;

    // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
    @JsonAlias("total_score")
    private Double totalScore;

    private Integer difficulty;
    private String bloom;
    private String source;
    private List<KnowledgeRef> knowledge;

    // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
    @JsonAlias("sub_questions")
    private List<SubQuestion> subQuestions;

    /** 非综合题的评分点；综合题的评分点正常放在 subQuestions[].rubric 内。 */
    private List<Rubric> rubric;

    private List<Evidence> evidence;

    // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
    @JsonAlias({"analysis", "explain"})
    private String explain;

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class KnowledgeRef {

        // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
        @JsonAlias("knowledge_id")
        private Long knowledgeId;
        private Double weight;
        /** PRIMARY / RELATED / CONFUSABLE */
        private String role;
    }

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class SubQuestion {
        private Integer no;
        private String stem;
        private Double score;
        private String answer;
        private List<Rubric> rubric;
    }

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class Rubric {

        // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
        @JsonAlias({"point", "point_text"})
        private String point;
        private Double score;

        // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
        @JsonAlias("knowledge_id")
        private Long knowledgeId;
    }

    // [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
    @Data
    public static class Evidence {

        // [注解] @JsonAlias：Jackson 反序列化别名：兼容历史或外部 JSON 字段名，把别名映射到规范字段；只影响入参解析，输出仍使用主字段名。
        @JsonAlias("material_id")
        private Long materialId;
        private Integer page;
        private String quote;
    }
}

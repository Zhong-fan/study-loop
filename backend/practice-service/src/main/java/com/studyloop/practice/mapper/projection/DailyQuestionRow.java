package com.studyloop.practice.mapper.projection;

import lombok.Data;

import java.time.LocalDateTime;

/** attempt + question 的扁平行，options/answer 仍是 JSON 字符串。 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：减少样板代码，让类专注于数据或配置语义；它不参与事务或数据库访问。
@Data
public class DailyQuestionRow {

    private Long attemptId;
    private Long questionId;
    private String stem;
    private String type;
    private String options;
    private String answer;
    private String analysis;
    private Double score;
    private Long costMs;
    private LocalDateTime answeredAt;
}

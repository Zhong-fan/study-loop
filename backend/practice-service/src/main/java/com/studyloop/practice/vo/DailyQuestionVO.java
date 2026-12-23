package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 某天详情里的一道题，包含展开所需的题干、选项、答案和解析。 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class DailyQuestionVO {

    private Long attemptId;
    private Long questionId;
    private String stem;
    private String type;
    private List<String> options = new ArrayList<>();
    private List<String> answer = new ArrayList<>();
    private String analysis;
    private Double score;
    private boolean correct;
    private Long costMs;
    private LocalDateTime answeredAt;
}

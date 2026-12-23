package com.studyloop.content.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class ExamItemVO {
    private Long id;
    private Integer seq;
    private String type;
    private String stem;
    private List<String> options;
    private String answer;
    private String analysis;
    private BigDecimal score;
    private Integer pageNo;
    private String sourceQuote;
    private Long knowledgeId;
}

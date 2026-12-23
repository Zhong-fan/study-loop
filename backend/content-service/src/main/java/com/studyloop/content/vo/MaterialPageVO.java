package com.studyloop.content.vo;

import lombok.Data;

/**
 * 一页文本。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class MaterialPageVO {

    private Integer pageNo;

    private String content;
}

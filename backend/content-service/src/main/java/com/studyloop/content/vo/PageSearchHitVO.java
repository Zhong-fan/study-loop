package com.studyloop.content.vo;

import lombok.Data;

/**
 * 搜索命中的一段文字。
 * <p>
 * snippet 是关键词前后各截一部分，避免把整页几万字都返回给前端。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class PageSearchHitVO {

    private Long materialId;

    private String materialTitle;

    private Integer pageNo;

    private String snippet;
}

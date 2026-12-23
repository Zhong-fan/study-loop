package com.studyloop.ai.config;

import lombok.Data;

// [注解] @Data：Lombok 生成访问器：配置或 AI 请求对象由配置绑定/反序列化使用；它不是数据库实体，也不直接访问 Mapper。
@Data
public class AiConfigRequest {

    /** 方案 id；测试/拉模型时用它取对应 key */
    private Long id;

    private String name;

    private Boolean enabled;

    private String baseUrl;

    private String model;

    /** 留空表示保持原 key 不变 */
    private String apiKey;
}

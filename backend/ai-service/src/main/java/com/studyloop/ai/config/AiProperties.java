package com.studyloop.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 大模型配置。
 * <p>
 * key 从环境变量读，仓库里不出现明文：
 * <pre>
 *   AI_API_KEY=sk-xxx
 * </pre>
 * 没配 key 时服务照常启动，接口返回"未配置"，前端降级到原题与自评。
 */
// [注解] @Data：Lombok 生成访问器：配置或 AI 请求对象由配置绑定/反序列化使用；它不是数据库实体，也不直接访问 Mapper。
@Data
// [注解] @Component：注册为通用 Spring 组件：由容器管理，交给启动流程、过滤器/调度器、配置或存储等辅助组件使用；它不是 HTTP Controller，不承担路由匹配。
@Component
// [注解] @ConfigurationProperties：把 app.ai 前缀的配置批量绑定到对象字段：集中管理模型、超时等一组参数，启动时完成类型转换；比在每个字段上重复写 @Value 更清晰。
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    /** 是否启用，关掉时所有 AI 接口直接返回未配置 */
    private boolean enabled = false;

    /** OpenAI 兼容的接口地址，DeepSeek、通义、Kimi 都行 */
    private String baseUrl = "https://api.deepseek.com";

    private String model = "deepseek-chat";

    private String apiKey = "";

    private int timeoutSeconds = 60;

    /** 配置不可用时是否直接启动失败（AI_STRICT=true） */
    private boolean strict = false;

    public boolean usable() {
        // 实际是否可用由当前用户的 AI 方案在 LlmClient 中校验；
        // 这里不能只看环境变量，否则个人 Key 会被误判为“未配置”。
        return true;
    }
}

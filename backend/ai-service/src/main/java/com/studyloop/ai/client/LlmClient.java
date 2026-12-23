package com.studyloop.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.ai.config.AiConfigService;
import com.studyloop.ai.config.AiProperties;
import com.studyloop.ai.config.AiRuntimeConfig;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.UUID;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 大模型客户端：OpenAI Responses API（POST /responses）。
 * <p>
 * 每次调用都从 {@link AiProperties} 读当前生效的 baseUrl / model / key，
 * 这样管理员在后台改完配置后不需要重启服务。
 */
// [注解] @Component：Spring 通用组件：封装代码驱动的外部调用（例如 RestClient）并供 Service 注入，避免业务代码直接 new 客户端；它和 @FeignClient 的声明式服务间调用是两种访问方式。
@Component
public class LlmClient {

    private final AiProperties properties;
    private final AiConfigService configService;
    private final Map<String, RestClient> clients = new ConcurrentHashMap<>();

    public LlmClient(AiProperties properties, AiConfigService configService) {
        this.properties = properties;
        this.configService = configService;
    }

    public String chat(String systemPrompt, String userPrompt) {
        return chat(systemPrompt, userPrompt, 1600);
    }

    /** 长答案题型（主观/代码/综合）需要更高输出上限，避免 JSON 被截断 */
    public String chat(String systemPrompt, String userPrompt, int maxOutputTokens) {
        AiRuntimeConfig config = currentConfig();
        if (!config.enabled()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 已停用：请在设置中启用当前方案");
        }
        return callWith(config.baseUrl(), config.model(), config.apiKey(), Map.of(
                "model", config.model(),
                "instructions", systemPrompt,
                "input", userPrompt,
                "max_output_tokens", maxOutputTokens
        ));
    }

    /**
     * 带图片的一次调用：把文本和图片一起放进 user 消息。
     * 图片用 data URL（data:image/png;base64,...），模型侧不需要公网地址。
     */
    public String chatWithImage(String systemPrompt, String userPrompt, String imageDataUrl) {
        AiRuntimeConfig config = currentConfig();
        if (!config.enabled()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 已停用：请在设置中启用当前方案");
        }
        return callWith(config.baseUrl(), config.model(), config.apiKey(), Map.of(
                "model", config.model(),
                "instructions", systemPrompt,
                "input", List.of(Map.of(
                        "role", "user",
                        "content", List.of(
                                Map.of("type", "input_text", "text", userPrompt),
                                Map.of("type", "input_image", "image_url", imageDataUrl)
                        )
                ))
        ));
    }

    /** 拉取 OpenAI 兼容网关的模型列表；OpenCode Go 走 /models */
    public List<String> listModels(String baseUrl, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "缺少 API Key，无法获取模型列表");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "缺少 Base URL");
        }
        JsonNode response = clientFor(baseUrl).get()
                .uri("/models")
                .header("Authorization", "Bearer " + apiKey)
                .retrieve()
                .body(JsonNode.class);
        if (response == null) {
            throw new IllegalStateException("模型列表接口返回空响应");
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : response.path("data")) {
            String id = item.path("id").asText("");
            if (!id.isBlank() && !result.contains(id)) {
                result.add(id);
            }
        }
        if (result.isEmpty()) {
            for (JsonNode item : response.path("models")) {
                String id = item.path("id").asText(item.asText(""));
                if (!id.isBlank() && !result.contains(id)) {
                    result.add(id);
                }
            }
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("接口没有返回可用模型");
        }
        result.sort(String::compareTo);
        return result;
    }

    /** 测试连接：发一个极小请求，返回耗时毫秒 */
    public long ping(String baseUrl, String model, String apiKey) {
        long start = System.currentTimeMillis();
        callWith(baseUrl, model, apiKey, Map.of(
                "model", model,
                "instructions", "只回复 OK",
                "input", "ping"
        ));
        return System.currentTimeMillis() - start;
    }

    private AiRuntimeConfig currentConfig() {
        return configService.currentForUser(UserContext.get());
    }

    private String callWith(String baseUrl, String model, String apiKey, Map<String, Object> body) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 未配置：缺少 API Key");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "AI 未配置：缺少 Base URL");
        }

        var request = clientFor(baseUrl).post()
                .uri("/responses")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON);
        // OpenCode Go 要求每个请求带会话头，否则返回 400 MissingSessionID
        if (baseUrl.contains("opencode.ai")) {
            request = request.header("x-opencode-session", UUID.randomUUID().toString());
        }
        JsonNode response = request.body(body).retrieve().body(JsonNode.class);

        if (response == null) {
            throw new IllegalStateException("大模型返回空响应");
        }
        return extractText(response);
    }

    private RestClient clientFor(String baseUrl) {
        // 外部 baseUrl 由用户输入，缓存必须有上限，避免无限创建 HttpClient
        if (clients.size() >= 32 && !clients.containsKey(baseUrl)) {
            clients.clear();
        }
        return clients.computeIfAbsent(baseUrl, url -> {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(Duration.ofSeconds(properties.getTimeoutSeconds()));
            return RestClient.builder()
                    .baseUrl(url)
                    .requestFactory(factory)
                    .build();
        });
    }

    /**
     * 从 Responses API 的结构里取正文：
     * output[] → 找到 type=message → content[] → 找 type=output_text → text。
     * 有些实现会把正文直接放在 output_text 字段，这里一并兜住。
     */
    private String extractText(JsonNode response) {
        JsonNode output = response.path("output");
        if (output.isArray()) {
            for (JsonNode item : output) {
                if ("message".equals(item.path("type").asText())) {
                    for (JsonNode content : item.path("content")) {
                        if ("output_text".equals(content.path("type").asText())) {
                            String text = content.path("text").asText("");
                            if (!text.isBlank()) {
                                return text;
                            }
                        }
                    }
                }
            }
        }

        String fallback = response.path("output_text").asText("");
        if (!fallback.isBlank()) {
            return fallback;
        }
        throw new IllegalStateException("大模型响应里没有正文");
    }
}

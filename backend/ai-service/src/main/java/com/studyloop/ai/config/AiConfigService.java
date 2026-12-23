package com.studyloop.ai.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.studyloop.ai.entity.AiConfig;
import com.studyloop.ai.mapper.AiConfigMapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI 配置：每个学生自己的方案 + 本机环境变量兜底。
 * <p>
 * 不提供平台共享配置；未配置个人方案时只读取本机 .env 的 AI_* 变量。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class AiConfigService {

    private static final Logger LOG = LoggerFactory.getLogger(AiConfigService.class);
    private static final long CACHE_MILLIS = 10_000;

    private final AiConfigMapper mapper;
    private final AiProperties properties;
    private final ConfigCipher cipher;

    private final boolean envEnabled;
    private final String envBaseUrl;
    private final String envModel;
    private final String envApiKey;
    private final boolean envFallbackAllowed;

    private final Map<Long, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(AiRuntimeConfig config, long at) {
    }

    public AiConfigService(AiConfigMapper mapper, AiProperties properties, ConfigCipher cipher) {
        this.mapper = mapper;
        this.properties = properties;
        this.cipher = cipher;
        this.envEnabled = properties.isEnabled();
        this.envBaseUrl = properties.getBaseUrl();
        this.envModel = properties.getModel();
        this.envApiKey = properties.getApiKey();
        this.envFallbackAllowed = "dev".equalsIgnoreCase(System.getenv().getOrDefault("APP_ENV", "dev"));
    }

    public AiRuntimeConfig current() {
        return currentForUser(UserContext.get());
    }

    public AiRuntimeConfig currentForUser(Long userId) {
        long uid = userId == null ? -1L : userId;
        Cached cached = cache.get(uid);
        if (cached != null && System.currentTimeMillis() - cached.at() < CACHE_MILLIS) {
            return cached.config();
        }
        AiRuntimeConfig config = resolve(uid);
        cache.put(uid, new Cached(config, System.currentTimeMillis()));
        return config;
    }

    public List<Map<String, Object>> listProfiles(Long userId) {
        List<AiConfig> rows = mapper.selectList(new LambdaQueryWrapper<AiConfig>()
                .eq(AiConfig::getUserId, userId == null ? -1L : userId)
                .orderByDesc(AiConfig::getActive)
                .orderByAsc(AiConfig::getId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (AiConfig row : rows) {
            result.add(view(row));
        }
        return result;
    }

    public Map<String, Object> currentView(Long userId) {
        long uid = userId == null ? -1L : userId;
        AiConfig own = findActive(uid);
        if (own != null) {
            Map<String, Object> view = view(own);
            view.put("source", "我的配置");
            return view;
        }
        Map<String, Object> view = envView();
        view.put("source", "环境变量");
        return view;
    }

    public synchronized Map<String, Object> create(AiConfigRequest request, Long userId) {
        long uid = userId == null ? -1L : userId;
        if (request.getApiKey() == null || request.getApiKey().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "新方案需要 API Key；未配置时使用本机环境变量兜底");
        }
        long count = mapper.selectCount(new LambdaQueryWrapper<AiConfig>().eq(AiConfig::getUserId, uid));
        AiRuntimeConfig base = currentForUser(uid);
        AiConfig row = new AiConfig();
        row.setUserId(uid);
        row.setName(firstNonBlank(request.getName(), "方案 " + (count + 1)));
        row.setActive(count == 0 ? 1 : 0);
        row.setEnabled(Boolean.FALSE.equals(request.getEnabled()) ? 0 : 1);
        row.setBaseUrl(firstNonBlank(request.getBaseUrl(), base.baseUrl()));
        row.setModel(firstNonBlank(request.getModel(), base.model()));
        row.setApiKeyEnc(encrypt(request.getApiKey()));
        row.setUpdatedBy(uid);
        row.setUpdatedAt(LocalDateTime.now());
        mapper.insert(row);
        invalidate(uid);
        return view(mapper.selectById(row.getId()));
    }

    public synchronized Map<String, Object> update(Long id, AiConfigRequest request, Long userId) {
        AiConfig row = requireOwned(id, userId);
        if (request.getName() != null && !request.getName().isBlank()) {
            row.setName(request.getName().trim());
        }
        if (request.getEnabled() != null) {
            row.setEnabled(request.getEnabled() ? 1 : 0);
        }
        if (request.getBaseUrl() != null && !request.getBaseUrl().isBlank()) {
            row.setBaseUrl(request.getBaseUrl().trim());
        }
        if (request.getModel() != null && !request.getModel().isBlank()) {
            row.setModel(request.getModel().trim());
        }
        String encrypted = encrypt(request.getApiKey());
        if (encrypted != null) {
            row.setApiKeyEnc(encrypted);
        }
        row.setUpdatedBy(userId);
        row.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(row);
        invalidate(userId);
        return view(mapper.selectById(id));
    }

    public synchronized void activate(Long id, Long userId) {
        AiConfig row = requireOwned(id, userId);
        activateRow(row);
        row.setUpdatedBy(userId);
        row.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(row);
        invalidate(userId);
    }

    public synchronized void delete(Long id, Long userId) {
        requireOwned(id, userId);
        mapper.deleteById(id);
        invalidate(userId);
    }

    public synchronized Map<String, Object> save(AiConfigRequest request, Long userId) {
        AiConfig active = findActive(userId == null ? -1L : userId);
        if (active == null) {
            return create(request, userId);
        }
        return update(active.getId(), request, userId);
    }

    /** 测试连接/拉模型：请求里的临时值 > 当前学生的方案 > 环境变量 */
    public AiRuntimeConfig preview(AiConfigRequest request, Long userId) {
        AiConfig row = null;
        if (request != null && request.getId() != null) {
            row = requireOwned(request.getId(), userId);
        } else {
            row = findActive(userId == null ? -1L : userId);
        }
        AiRuntimeConfig base = row == null ? envConfig() : toRuntime(row);
        String requestedBaseUrl = request == null ? null : request.getBaseUrl();
        String requestedApiKey = request == null ? null : request.getApiKey();
        boolean customBase = requestedBaseUrl != null && !requestedBaseUrl.isBlank();
        boolean customKey = requestedApiKey != null && !requestedApiKey.isBlank();
        if (customBase && !customKey) {
            // 不允许用本机兜底 Key 去请求用户临时填写的地址，避免 Key 外泄 / SSRF
            throw new IllegalArgumentException("测试自定义 Base URL 时必须同时填写 API Key");
        }
        String apiKey = customKey ? requestedApiKey.trim() : base.apiKey();
        return new AiRuntimeConfig(
                request == null || request.getEnabled() == null ? base.enabled() : request.getEnabled(),
                firstNonBlank(requestedBaseUrl, base.baseUrl()),
                firstNonBlank(request == null ? null : request.getModel(), base.model()),
                apiKey,
                base.fromDb(),
                base.updatedAt(),
                base.updatedBy());
    }

    private AiRuntimeConfig resolve(long uid) {
        AiConfig own = findActive(uid);
        if (own != null) {
            return toRuntime(own);
        }
        return envConfig();
    }

    private AiConfig findActive(Long userId) {
        return mapper.selectOne(new LambdaQueryWrapper<AiConfig>()
                .eq(AiConfig::getUserId, userId)
                .eq(AiConfig::getActive, 1)
                .orderByAsc(AiConfig::getId)
                .last("LIMIT 1"));
    }

    private void activateRow(AiConfig row) {
        mapper.update(null, new LambdaUpdateWrapper<AiConfig>()
                .eq(AiConfig::getUserId, row.getUserId())
                .set(AiConfig::getActive, 0));
        row.setActive(1);
        mapper.updateById(row);
    }

    private AiConfig requireOwned(Long id, Long userId) {
        AiConfig row = id == null ? null : mapper.selectById(id);
        long uid = userId == null ? -1L : userId;
        if (row == null || !Long.valueOf(uid).equals(row.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "AI 配置方案不存在");
        }
        return row;
    }

    private AiRuntimeConfig toRuntime(AiConfig row) {
        boolean enabled = row.getEnabled() == null || row.getEnabled() == 1;
        String baseUrl = firstNonBlank(row.getBaseUrl(), envBaseUrl);
        String model = firstNonBlank(row.getModel(), envModel);
        String apiKey = envApiKey;
        if (row.getApiKeyEnc() != null && !row.getApiKeyEnc().isBlank()) {
            try {
                apiKey = cipher.decrypt(row.getApiKeyEnc());
            } catch (Exception e) {
                LOG.warn("AI 配置 {} 的 key 解密失败，回退环境变量: {}", row.getId(), e.getMessage());
            }
        }
        return new AiRuntimeConfig(enabled, baseUrl, model, apiKey, true, row.getUpdatedAt(), row.getUpdatedBy());
    }

    private AiRuntimeConfig envConfig() {
        // 平台 Key 只允许本地 dev 兜底；正式环境必须由用户配置自己的 Key
        if (!envFallbackAllowed) {
            return new AiRuntimeConfig(false, "", "", "", false, null, null);
        }
        return new AiRuntimeConfig(envEnabled, envBaseUrl, envModel, envApiKey, false, null, null);
    }

    private Map<String, Object> view(AiConfig row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", row.getId());
        view.put("name", row.getName());
        view.put("active", Integer.valueOf(1).equals(row.getActive()));
        view.put("enabled", row.getEnabled() == null || row.getEnabled() == 1);
        view.put("baseUrl", row.getBaseUrl());
        view.put("model", row.getModel());
        view.put("keySet", row.getApiKeyEnc() != null && !row.getApiKeyEnc().isBlank());
        view.put("updatedAt", row.getUpdatedAt());
        view.put("updatedBy", row.getUpdatedBy());
        return view;
    }

    private Map<String, Object> envView() {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", null);
        view.put("name", "环境变量");
        view.put("active", true);
        view.put("enabled", envEnabled);
        view.put("baseUrl", envBaseUrl);
        view.put("model", envModel);
        view.put("keySet", envApiKey != null && !envApiKey.isBlank());
        view.put("updatedAt", null);
        view.put("updatedBy", null);
        return view;
    }

    private void invalidate(Long userId) {
        cache.remove(userId == null ? -1L : userId);
    }

    private String encrypt(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }
        return cipher.encrypt(apiKey.trim());
    }

    private String firstNonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}

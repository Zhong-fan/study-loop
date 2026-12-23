package com.studyloop.ai.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigCipherTest {

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象验证配置加密行为，不依赖运行中的微服务和数据库。
    @Test
    void rejectsMissingSecret() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> new ConfigCipher(" "));
        assertTrue(error.getMessage().contains("AI_CONFIG_SECRET"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象验证配置加密行为，不依赖运行中的微服务和数据库。
    @Test
    void encryptsAndDecryptsWithConfiguredSecret() {
        ConfigCipher cipher = new ConfigCipher("test-secret-for-ai-config-cipher");

        String encrypted = cipher.encrypt("plain-ai-key");

        assertNotEquals("plain-ai-key", encrypted);
        assertEquals("plain-ai-key", cipher.decrypt(encrypted));
    }
}

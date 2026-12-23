package com.studyloop.common.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserContextTest {

    // [注解] @AfterEach：每个测试结束后执行：清理 ThreadLocal/静态状态（如 UserContext），避免不同用例共享线程或静态变量导致互相污染。
    @AfterEach
    void clear() {
        UserContext.clear();
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void normalUserOwnsOwnContent() {
        UserContext.set(7L, "STUDENT");
        assertEquals(7L, UserContext.requireUserId());
        assertEquals(7L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void adminContentModeSeparatesActorFromOwner() {
        UserContext.set(1L, "ADMIN", 9L);
        assertEquals(1L, UserContext.requireUserId());
        assertEquals(9L, UserContext.requireContentOwnerId());
        assertTrue(UserContext.isContentMode());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void adminWithoutOwnerIsNormalMode() {
        UserContext.set(1L, "ADMIN");
        assertEquals(1L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void clearRemovesContentOwner() {
        UserContext.set(1L, "ADMIN", 9L);
        UserContext.clear();
        assertNull(UserContext.get());
        assertNull(UserContext.getContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }
}

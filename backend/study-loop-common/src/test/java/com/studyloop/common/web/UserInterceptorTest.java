package com.studyloop.common.web;

import com.studyloop.common.context.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class UserInterceptorTest {

    private final UserInterceptor interceptor = new UserInterceptor();

    // [注解] @AfterEach：每个测试结束后执行：清理 ThreadLocal/静态状态（如 UserContext），避免不同用例共享线程或静态变量导致互相污染。
    @AfterEach
    void clear() {
        UserContext.clear();
    }

    private MockHttpServletResponse run(String userId, String role, String owner) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (userId != null) {
            request.addHeader("X-User-Id", userId);
        }
        if (role != null) {
            request.addHeader("X-User-Role", role);
        }
        if (owner != null) {
            request.addHeader("X-Content-Owner-Id", owner);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        return response;
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void studentCannotEnterContentMode() {
        run("7", "STUDENT", "9");
        assertEquals(7L, UserContext.requireUserId());
        assertEquals(7L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void adminCanEnterContentMode() {
        run("1", "ADMIN", "9");
        assertEquals(1L, UserContext.requireUserId());
        assertEquals(9L, UserContext.requireContentOwnerId());
        assertTrue(UserContext.isContentMode());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void invalidOwnerFallsBackToOwnContent() {
        run("1", "ADMIN", "not-a-number");
        assertEquals(1L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }
}

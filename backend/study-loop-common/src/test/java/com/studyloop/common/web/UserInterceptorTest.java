package com.studyloop.common.web;

import com.studyloop.common.context.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class UserInterceptorTest {

    private final UserInterceptor interceptor = new UserInterceptor();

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

    @Test
    void studentCannotEnterContentMode() {
        run("7", "STUDENT", "9");
        assertEquals(7L, UserContext.requireUserId());
        assertEquals(7L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    @Test
    void adminCanEnterContentMode() {
        run("1", "ADMIN", "9");
        assertEquals(1L, UserContext.requireUserId());
        assertEquals(9L, UserContext.requireContentOwnerId());
        assertTrue(UserContext.isContentMode());
    }

    @Test
    void invalidOwnerFallsBackToOwnContent() {
        run("1", "ADMIN", "not-a-number");
        assertEquals(1L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }
}

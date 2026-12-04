package com.studyloop.common.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserContextTest {

    @AfterEach
    void clear() {
        UserContext.clear();
    }

    @Test
    void normalUserOwnsOwnContent() {
        UserContext.set(7L, "STUDENT");
        assertEquals(7L, UserContext.requireUserId());
        assertEquals(7L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    @Test
    void adminContentModeSeparatesActorFromOwner() {
        UserContext.set(1L, "ADMIN", 9L);
        assertEquals(1L, UserContext.requireUserId());
        assertEquals(9L, UserContext.requireContentOwnerId());
        assertTrue(UserContext.isContentMode());
    }

    @Test
    void adminWithoutOwnerIsNormalMode() {
        UserContext.set(1L, "ADMIN");
        assertEquals(1L, UserContext.requireContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }

    @Test
    void clearRemovesContentOwner() {
        UserContext.set(1L, "ADMIN", 9L);
        UserContext.clear();
        assertNull(UserContext.get());
        assertNull(UserContext.getContentOwnerId());
        assertFalse(UserContext.isContentMode());
    }
}

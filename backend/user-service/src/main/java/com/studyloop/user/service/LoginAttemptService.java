package com.studyloop.user.service;

import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败锁定。
 * <p>
 * 单实例内存实现：按用户名累计失败次数，5 次锁 5 分钟。多实例部署时换成 Redis。
 */
@Service
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(5);

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public void checkAllowed(String username) {
        String key = key(username);
        Attempt attempt = attempts.get(key);
        if (attempt == null) {
            return;
        }
        Instant now = Instant.now();
        if (attempt.lockedUntil != null && now.isBefore(attempt.lockedUntil)) {
            long seconds = Duration.between(now, attempt.lockedUntil).toSeconds();
            throw new BizException(ErrorCode.BUSINESS_ERROR,
                    "登录失败次数过多，请 " + Math.max(1, (seconds + 59) / 60) + " 分钟后再试");
        }
        if (attempt.lockedUntil != null && !now.isBefore(attempt.lockedUntil)) {
            attempts.remove(key);
        }
    }

    public void recordFailure(String username) {
        String key = key(username);
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());
        attempt.failures++;
        if (attempt.failures >= MAX_FAILURES) {
            attempt.lockedUntil = Instant.now().plus(LOCK_TIME);
        }
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    private String key(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private static class Attempt {
        private int failures;
        private Instant lockedUntil;
    }
}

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
 * 按「用户名 + 来源 IP」计数，5 次锁 5 分钟；同一账号从其他 IP 仍可登录，
 * 避免攻击者用错密码把管理员全局锁死。单实例内存实现，多实例需换 Redis。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(5);
    private static final int MAX_ENTRIES = 10_000;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public void checkAllowed(String username, String clientIp) {
        String key = key(username, clientIp);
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

    public void recordFailure(String username, String clientIp) {
        cleanupIfNeeded();
        String key = key(username, clientIp);
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());
        attempt.failures++;
        attempt.lastFailure = Instant.now();
        if (attempt.failures >= MAX_FAILURES) {
            attempt.lockedUntil = Instant.now().plus(LOCK_TIME);
        }
    }

    public void recordSuccess(String username, String clientIp) {
        attempts.remove(key(username, clientIp));
    }

    private void cleanupIfNeeded() {
        if (attempts.size() <= MAX_ENTRIES) {
            return;
        }
        Instant cutoff = Instant.now().minus(LOCK_TIME.multipliedBy(2));
        attempts.entrySet().removeIf(e -> e.getValue().lastFailure != null
                && e.getValue().lastFailure.isBefore(cutoff));
    }

    private String key(String username, String clientIp) {
        String user = username == null ? "" : username.trim().toLowerCase();
        String ip = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp;
        return user + "|" + ip;
    }

    private static class Attempt {
        private int failures;
        private Instant lockedUntil;
        private Instant lastFailure;
    }
}

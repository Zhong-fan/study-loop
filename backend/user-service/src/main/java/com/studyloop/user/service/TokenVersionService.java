package com.studyloop.user.service;

import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * token 版本号：数据库是事实来源，Redis 做网关的快速查询缓存。
 * <p>
 * 禁用/启用/改角色时递增；JWT 里带 ver，网关比对不上就拒绝。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class TokenVersionService {

    private static final Logger LOG = LoggerFactory.getLogger(TokenVersionService.class);
    private static final String KEY_PREFIX = "auth:ver:";

    private final UserMapper userMapper;
    private final StringRedisTemplate redisTemplate;

    public TokenVersionService(UserMapper userMapper, StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.redisTemplate = redisTemplate;
    }

    public int current(User user) {
        return user.getTokenVersion() == null ? 0 : user.getTokenVersion();
    }

    /** 登录时把当前版本写入 Redis，旧 token 对应的 key 会被覆盖。 */
    public void sync(Long userId, int version) {
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + userId, String.valueOf(version));
        } catch (Exception e) {
            // Redis 不可用时不能让登录失败；网关查不到 key 会降级放行
            LOG.warn("同步 token 版本到 Redis 失败 userId={} version={}", userId, version, e);
        }
    }

    /** 递增数据库版本并刷新 Redis；返回新版本。 */
    public int bump(User user) {
        int next = current(user) + 1;
        user.setTokenVersion(next);
        userMapper.updateById(user);
        sync(user.getId(), next);
        return next;
    }
}

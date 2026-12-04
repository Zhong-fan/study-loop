package com.studyloop.user.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.user.dto.LoginRequest;
import com.studyloop.user.dto.RegisterRequest;
import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import com.studyloop.user.service.AuthService;
import com.studyloop.user.service.LoginAttemptService;
import com.studyloop.user.service.TokenVersionService;
import com.studyloop.user.util.JwtHelper;
import com.studyloop.user.vo.LoginVO;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 注册与登录。
 * <p>
 * 密码用 BCrypt 加密：同样的密码每次加密结果都不同，
 * 所以不能"把用户输入的密码加密后和数据库比对"，只能 checkpw。
 */
@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger LOG = LoggerFactory.getLogger(AuthServiceImpl.class);
    /** 用户不存在时也跑一次 BCrypt，避免用响应时间枚举用户名 */
    private static final String DUMMY_HASH = BCrypt.hashpw("dummy-password-not-used");

    private static final Set<String> WEAK_PASSWORDS = Set.of(
            "12345678", "123456789", "password", "password1", "qwerty123",
            "admin123", "11111111", "abc12345", "a1234567"
    );

    private final UserMapper userMapper;
    private final LoginAttemptService loginAttempts;
    private final TokenVersionService tokenVersions;

    public AuthServiceImpl(UserMapper userMapper, LoginAttemptService loginAttempts,
                           TokenVersionService tokenVersions) {
        this.userMapper = userMapper;
        this.loginAttempts = loginAttempts;
        this.tokenVersions = tokenVersions;
    }

    @Override
    public Long register(RegisterRequest request) {
        String username = request.getUsername().trim();
        if (WEAK_PASSWORDS.contains(request.getPassword().toLowerCase())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "密码过于常见，请换一个字母和数字组合");
        }

        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        User exists = userMapper.selectOne(wrapper);
        if (exists != null) {
            throw new BizException(ErrorCode.BUSINESS_ERROR, "用户名已被占用");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(request.getPassword()));
        user.setNickname(request.getNickname() == null || request.getNickname().isBlank()
                ? username
                : request.getNickname().trim());
        // 注册一律是学生；管理员由 AdminInitializer 在启动时创建
        user.setRole("STUDENT");
        user.setCreatedAt(LocalDateTime.now());
        user.setDeleted(0);

        userMapper.insert(user);
        return user.getId();
    }

    @Override
    public LoginVO login(LoginRequest request) {
        return login(request, "unknown");
    }

    @Override
    public LoginVO login(LoginRequest request, String clientIp) {
        String attemptKey = request.getUsername().trim();
        loginAttempts.checkAllowed(attemptKey, clientIp);
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", request.getUsername().trim());
        User user = userMapper.selectOne(wrapper);

        // 用户不存在和密码错误返回同一句提示，避免别人拿接口试出哪些用户名存在
        boolean passwordOk = BCrypt.checkpw(request.getPassword(),
                user == null ? DUMMY_HASH : user.getPassword());
        if (user == null || user.getDeleted() == 1 || !passwordOk) {
            loginAttempts.recordFailure(attemptKey, clientIp);
            LOG.warn("登录失败 username={} ip={}", attemptKey, clientIp);
            throw new BizException(ErrorCode.BUSINESS_ERROR, "用户名或密码错误");
        }
        loginAttempts.recordSuccess(attemptKey, clientIp);

        LoginVO vo = new LoginVO();
        String role = user.getRole() == null ? "STUDENT" : user.getRole();
        int tokenVersion = tokenVersions.current(user);
        tokenVersions.sync(user.getId(), tokenVersion);
        vo.setToken(JwtHelper.create(user.getId(), role, tokenVersion));
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setRole(role);
        return vo;
    }
}

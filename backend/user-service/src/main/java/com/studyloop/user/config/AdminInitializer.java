package com.studyloop.user.config;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 启动时确保管理员存在。
 * <p>
 * 早期做法是"注册名等于 admin 就给管理员"，但那意味着谁先注册谁就是管理员。
 * 现在改成由服务自己创建：已经存在就跳过，不存在就用配置里的密码建一个。
 * 密码必须通过 ADMIN_PASSWORD 显式配置，仓库不提供默认口令。
 */
// [注解] @Component：注册为通用 Spring 组件：由容器管理，交给启动流程、过滤器/调度器、配置或存储等辅助组件使用；它不是 HTTP Controller，不承担路由匹配。
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserMapper userMapper;
    private final String adminUsername;
    private final String adminPassword;
    private final String appEnv;

    public AdminInitializer(UserMapper userMapper,
                            // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
                            @Value("${app.admin.username:admin}") String adminUsername,
                            // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
                            @Value("${app.admin.password:}") String adminPassword,
                            // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
                            @Value("${APP_ENV:prod}") String appEnv) {
        this.userMapper = userMapper;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.appEnv = appEnv;
    }

    private void checkPasswordPolicy() {
        if (adminPassword == null || adminPassword.isBlank()
                || "123456".equals(adminPassword)
                || adminPassword.length() < 8
                || !adminPassword.matches(".*[A-Za-z].*")
                || !adminPassword.matches(".*\\d.*")) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD 未配置或强度不足：至少 8 位且包含字母和数字，禁止使用 123456");
        }
    }

    // [注解] @Override：实现 Spring 配置或扩展接口（如 WebMvcConfigurer）：启动时由框架回调；@Override 保证签名与框架约定一致，注释只表达重写关系。
    @Override
    public void run(ApplicationArguments args) {
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        checkPasswordPolicy();
        wrapper.eq("username", adminUsername);
        User existing = userMapper.selectOne(wrapper);
        if (existing != null) {
            if (BCrypt.checkpw("123456", existing.getPassword())) {
                existing.setPassword(BCrypt.hashpw(adminPassword));
                userMapper.updateById(existing);
                LOG.warn("管理员仍在使用默认密码 123456，已按 ADMIN_PASSWORD 重置");
            }
            return;
        }

        User admin = new User();
        admin.setUsername(adminUsername);
        admin.setPassword(BCrypt.hashpw(adminPassword));
        admin.setNickname("管理员");
        admin.setRole("ADMIN");
        admin.setCreatedAt(LocalDateTime.now());
        admin.setDeleted(0);
        userMapper.insert(admin);

        LOG.warn("已创建默认管理员 {}，请尽快修改密码（ADMIN_PASSWORD）", adminUsername);
    }
}

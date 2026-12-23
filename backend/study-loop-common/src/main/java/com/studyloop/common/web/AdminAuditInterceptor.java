package com.studyloop.common.web;

import com.studyloop.common.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 管理员内容模式的写操作审计。
 * <p>
 * 只记录非 GET 请求；普通用户请求没有 contentOwner，不会落审计。
 * 审计失败只记日志，不影响主业务（课程项目取舍；生产应改 outbox）。
 */
// [注解] @Component：注册为通用 Spring 组件：由容器管理，交给启动流程、过滤器/调度器、配置或存储等辅助组件使用；它不是 HTTP Controller，不承担路由匹配。
@Component
public class AdminAuditInterceptor implements HandlerInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(AdminAuditInterceptor.class);

    private final JdbcTemplate jdbcTemplate;

    public AdminAuditInterceptor(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // [注解] @Override：Java 覆写标记：告诉编译器本方法覆盖父类或接口签名；它只做编译期校验，不改变 Spring 注入、事务或 MyBatis 运行时行为。
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        if (!UserContext.isContentMode()) {
            return;
        }
        String method = request.getMethod();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO admin_content_audit(actor_id, owner_id, method, path, status, created_at) VALUES (?,?,?,?,?,NOW())",
                    UserContext.requireUserId(),
                    UserContext.requireContentOwnerId(),
                    method,
                    request.getRequestURI(),
                    response.getStatus());
        } catch (Exception e) {
            // 审计失败不能阻断业务，但必须能在日志里查到
            LOG.error("写入管理员内容审计失败 actor={} owner={} path={}",
                    UserContext.get(), UserContext.getContentOwnerId(), request.getRequestURI(), e);
        }
    }
}

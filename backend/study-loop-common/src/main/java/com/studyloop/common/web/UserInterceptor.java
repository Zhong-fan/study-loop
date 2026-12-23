package com.studyloop.common.web;

import com.studyloop.common.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 把网关传过来的 X-User-Id 存进 UserContext。
 * <p>
 * 这里不校验 token —— token 已经在网关校验过了，
 * 业务服务只信任这个请求头（所以业务服务的端口不要直接暴露到公网）。
 */
public class UserInterceptor implements HandlerInterceptor {

    // [注解] @Override：Java 覆写标记：告诉编译器本方法覆盖父类或接口签名；它只做编译期校验，不改变 Spring 注入、事务或 MyBatis 运行时行为。
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String userId = request.getHeader("X-User-Id");
        if (userId != null && !userId.isBlank()) {
            String role = request.getHeader("X-User-Role");
            Long contentOwner = null;
            String owner = request.getHeader("X-Content-Owner-Id");
            // 只有管理员可以携带内容模式；网关已剥离非管理员，这里再兜一层
            if ("ADMIN".equalsIgnoreCase(role) && owner != null && !owner.isBlank()) {
                try {
                    long parsed = Long.parseLong(owner.trim());
                    if (parsed > 0) {
                        contentOwner = parsed;
                    }
                } catch (NumberFormatException ignored) {
                    // 非法头按普通请求处理
                }
            }
            UserContext.set(Long.valueOf(userId), role, contentOwner);
        }
        return true;
    }

    // [注解] @Override：Java 覆写标记：告诉编译器本方法覆盖父类或接口签名；它只做编译期校验，不改变 Spring 注入、事务或 MyBatis 运行时行为。
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 一定要清理，Tomcat 线程是复用的
        UserContext.clear();
    }
}

package com.studyloop.practice.config;

import com.studyloop.common.web.AdminAuditInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 练习服务的 MVC 拦截器：只追加内容模式审计，不覆盖 common 的 UserInterceptor。 */
// [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
@Configuration
public class PracticeWebConfig implements WebMvcConfigurer {

    private final AdminAuditInterceptor adminAuditInterceptor;

    public PracticeWebConfig(AdminAuditInterceptor adminAuditInterceptor) {
        this.adminAuditInterceptor = adminAuditInterceptor;
    }

    // [注解] @Override：实现 Spring 配置或扩展接口（如 WebMvcConfigurer）：启动时由框架回调；@Override 保证签名与框架约定一致，注释只表达重写关系。
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminAuditInterceptor).addPathPatterns("/**").order(1);
    }
}


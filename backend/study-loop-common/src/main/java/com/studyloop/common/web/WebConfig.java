package com.studyloop.common.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册拦截器。
 * <p>
 * 注意：这个类只在基于 Servlet 的服务里生效（course / auth / review）。
 * 网关是 WebFlux，不能引入 common 模块。
 */
// [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
@Configuration
public class WebConfig implements WebMvcConfigurer {

    // [注解] @Override：Java 覆写标记：告诉编译器本方法覆盖父类或接口签名；它只做编译期校验，不改变 Spring 注入、事务或 MyBatis 运行时行为。
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UserInterceptor()).addPathPatterns("/**");
    }
}

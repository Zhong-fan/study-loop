package com.studyloop.common.internal;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.beans.factory.annotation.Value;

/**
 * 内部调用凭证的自动装配。
 * <p>
 * 通过 `META-INF/spring/...AutoConfiguration.imports` 生效，
 * 各服务不用改代码，只要在 yml 里打开 `app.internal.enabled`。
 */
// [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
@Configuration(proxyBeanMethods = false)
// [注解] @ConditionalOnProperty：按配置条件装配 Bean：例如存储后端或内部鉴权由开关决定是否创建，避免同类 Bean 同时存在或未启用时仍影响启动。
@ConditionalOnProperty(name = "app.internal.enabled", havingValue = "true")
public class InternalAuthAutoConfiguration {

    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger(InternalAuthAutoConfiguration.class);

    /** 服务端：校验进来的请求 */
    // [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
    @Configuration(proxyBeanMethods = false)
    // [注解] @ConditionalOnWebApplication：只在 Servlet Web 应用生效：依赖 Servlet Filter 的内部鉴权配置不会污染非 Web 进程；与 @ConditionalOnClass 一起收窄自动装配范围。
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class ServletConfig {

        // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
        @Bean
        public FilterRegistrationBean<InternalTokenFilter> internalTokenFilter(
                // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
                @Value("${app.internal.token}") String token) {
            if (token == null || token.isBlank()) {
                throw new IllegalStateException("INTERNAL_TOKEN 不能为空：服务间调用会失去保护");
            }
            FilterRegistrationBean<InternalTokenFilter> bean = new FilterRegistrationBean<>();
            bean.setFilter(new InternalTokenFilter(token));
            bean.addUrlPatterns("/*");
            bean.setOrder(-100);
            return bean;
        }
    }

    /** 客户端：Feign 调兄弟服务时自动带上 token */
    // [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
    @Configuration(proxyBeanMethods = false)
    // [注解] @ConditionalOnClass：类路径条件：只有对应类（例如 Feign 的 RequestInterceptor）在 classpath 上时才装配这段配置，让共享 common 模块能安全服务不同依赖组合的服务。
    @ConditionalOnClass(RequestInterceptor.class)
    static class FeignConfig {

        // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
        @Bean
        public RequestInterceptor internalTokenInterceptor(
                // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
                @Value("${app.internal.token}") String token) {
            if (token == null || token.isBlank()) {
                throw new IllegalStateException("INTERNAL_TOKEN 不能为空：服务间调用会失去保护");
            }
            return template -> template.header(InternalTokenFilter.HEADER, token);
        }
    }
}

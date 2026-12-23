package com.studyloop.content.client;

import com.studyloop.common.internal.InternalTokenFilter;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

/** ai-service 直连时的内部凭证，避免异步任务被网关当成未登录。 */
public class AiFeignConfig {
    // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
    @Bean
    // [注解] @Value：从外部配置注入值：配置来源包括仓库根目录 .env、环境变量或 application.yml；把密钥、超时和开关集中起来，避免硬编码在业务代码中。
    public RequestInterceptor aiInternalToken(@Value("${app.internal.token}") String token) {
        return template -> template.header(InternalTokenFilter.HEADER, token);
    }
}

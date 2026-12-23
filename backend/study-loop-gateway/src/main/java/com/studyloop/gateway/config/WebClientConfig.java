package com.studyloop.gateway.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/** 网关调用 user-service 内部接口用，按 Nacos 服务名负载均衡。 */
// [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
@Configuration
public class WebClientConfig {

    // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
    @Bean
    // [注解] @LoadBalanced：让 WebClient.Builder 使用负载均衡：Gateway 通过服务名调用下游实例，地址由 Nacos 解析；这和 @FeignClient 是两种不同的服务间调用方式。
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder();
    }
}

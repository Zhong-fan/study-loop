package com.studyloop.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;

/**
 * 教育 AI 服务。
 * <p>
 * 出题、评分要点、主观题判分都走这里，统一管模型、限流和调用记录。
 * 调用失败时不阻塞主流程：内容服务降级为原题，练习服务降级为自评。
 */
// [注解] @SpringBootApplication：微服务的启动入口：组合配置类、自动配置和组件扫描，main 中的 SpringApplication.run 据此启动独立 Spring Boot 进程；每个服务只加载自己的 classpath。
@SpringBootApplication
// [注解] @EnableDiscoveryClient：启用 Nacos 服务注册与发现：服务启动时注册实例，Gateway/Feign 可以通过服务名找到目标服务；服务地址不再写死为 IP 和端口。
@EnableDiscoveryClient
// [注解] @EnableFeignClients：扫描并注册 @FeignClient 接口：Service 注入到的是 Feign 代理，调用时经 Nacos 找到目标服务；声明式接口把跨服务 HTTP 契约集中在一个边界内。
@EnableFeignClients
// [注解] @ComponentScan：扩大组件扫描范围到 com.studyloop：当前服务只加载自己的 classpath，但还要装配共享 common 模块中的全局异常处理、用户上下文拦截器和内部调用配置。
@ComponentScan("com.studyloop")
public class AiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }
}

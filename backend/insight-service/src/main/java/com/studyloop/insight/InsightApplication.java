package com.studyloop.insight;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;

/**
 * 覆盖与调度服务。
 * <p>
 * 负责两件事：算知识点的覆盖率与正确率；按 1/3/7/14 天给每个知识点排下次复习。
 * 它不存题目，也不判分，只消费练习服务产生的作答结果。
 */
// [注解] @SpringBootApplication：微服务的启动入口：组合配置类、自动配置和组件扫描，main 中的 SpringApplication.run 据此启动独立 Spring Boot 进程；每个服务只加载自己的 classpath。
@SpringBootApplication
// [注解] @EnableDiscoveryClient：启用 Nacos 服务注册与发现：服务启动时注册实例，Gateway/Feign 可以通过服务名找到目标服务；服务地址不再写死为 IP 和端口。
@EnableDiscoveryClient
// [注解] @EnableFeignClients：扫描并注册 @FeignClient 接口：Service 注入到的是 Feign 代理，调用时经 Nacos 找到目标服务；声明式接口把跨服务 HTTP 契约集中在一个边界内。
@EnableFeignClients
// [注解] @ComponentScan：扩大组件扫描范围到 com.studyloop：当前服务只加载自己的 classpath，但还要装配共享 common 模块中的全局异常处理、用户上下文拦截器和内部调用配置。
@ComponentScan("com.studyloop")
public class InsightApplication {

    public static void main(String[] args) {
        SpringApplication.run(InsightApplication.class, args);
    }
}

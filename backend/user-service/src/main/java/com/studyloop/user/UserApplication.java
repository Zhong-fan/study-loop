package com.studyloop.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.ComponentScan;

/**
 * 账号服务启动类。
 * <p>
 * 只负责注册、登录、签发 token，业务数据一律不放在这个服务里。
 */
// [注解] @SpringBootApplication：微服务的启动入口：组合配置类、自动配置和组件扫描，main 中的 SpringApplication.run 据此启动独立 Spring Boot 进程；每个服务只加载自己的 classpath。
@SpringBootApplication
// [注解] @EnableDiscoveryClient：启用 Nacos 服务注册与发现：服务启动时注册实例，Gateway/Feign 可以通过服务名找到目标服务；服务地址不再写死为 IP 和端口。
@EnableDiscoveryClient
// [注解] @ComponentScan：扩大组件扫描范围到 com.studyloop：当前服务只加载自己的 classpath，但还要装配共享 common 模块中的全局异常处理、用户上下文拦截器和内部调用配置。
@ComponentScan("com.studyloop")
public class UserApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserApplication.class, args);
    }
}

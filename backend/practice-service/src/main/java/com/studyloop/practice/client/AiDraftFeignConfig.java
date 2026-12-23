package com.studyloop.practice.client;

import feign.Request;
import org.springframework.context.annotation.Bean;

import java.util.concurrent.TimeUnit;

/** 综合题/知识串草稿生成输出长、耗时长，放宽 AI 草稿读取超时。 */
public class AiDraftFeignConfig {
    // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
    @Bean
    public Request.Options aiDraftRequestOptions() {
        return new Request.Options(10, TimeUnit.SECONDS, 180, TimeUnit.SECONDS, true);
    }
}
package com.studyloop.content.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 * <p>
 * 只加了一个分页插件。不加的话 selectPage 不会真正拼 LIMIT，会查出全表。
 */
// [注解] @Configuration：配置类：在 Spring 启动阶段加载，集中声明 Bean 和框架装配；它不是 Controller/Service，不处理 HTTP 请求，也不写业务流程。
@Configuration
public class MybatisPlusConfig {

    // [注解] @Bean：把方法返回值注册为 Spring Bean：交给容器管理生命周期，供本服务的其他组件注入；适合装配第三方客户端、拦截器、分页插件等不能直接加组件注解的对象。
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}

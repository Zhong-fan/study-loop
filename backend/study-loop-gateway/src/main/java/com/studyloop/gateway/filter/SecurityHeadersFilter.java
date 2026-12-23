package com.studyloop.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 统一安全响应头。前端由 Nginx/Vite 单独托管，这里只保证经过网关的响应带齐基础头。
 */
// [注解] @Component：Spring 组件：注册进 Gateway 上下文，由 Gateway 过滤器链在请求进入业务服务前调用；这里承担鉴权/安全头等横切能力，不承载业务数据。
@Component
public class SecurityHeadersFilter implements GlobalFilter, Ordered {

    // [注解] @Override：实现网关过滤器/拦截器或框架接口方法：由 Gateway/Spring MVC 的请求生命周期调用；@Override 让编译器校验签名，避免框架升级后回调未被调用。
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        exchange.getResponse().getHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponse().getHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponse().getHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponse().getHeaders().set("Permissions-Policy", "geolocation=(), microphone=(), camera=()");
        exchange.getResponse().getHeaders().set("Content-Security-Policy",
                "default-src 'none'; frame-ancestors 'none'; base-uri 'none'");
        return chain.filter(exchange);
    }

    // [注解] @Override：实现网关过滤器/拦截器或框架接口方法：由 Gateway/Spring MVC 的请求生命周期调用；@Override 让编译器校验签名，避免框架升级后回调未被调用。
    @Override
    public int getOrder() {
        // 在 AuthFilter 之前把响应头挂上，401/404 也能带
        return -200;
    }
}

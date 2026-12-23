package com.studyloop.gateway.filter;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.hutool.jwt.JWTUtil;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 登录校验。
 * <p>
 * 流程：白名单直接放行 → 取 Authorization 头 → 验签 → 把 userId 塞进 X-User-Id → 转发。
 * 业务服务只认这个头，不再自己解析 token。
 * <p>
 * 这里的 SECRET 必须和 auth 服务里签名用的保持一致。
 */
// [注解] @Component：Spring 组件：注册进 Gateway 上下文，由 Gateway 过滤器链在请求进入业务服务前调用；这里承担鉴权/安全头等横切能力，不承载业务数据。
@Component
public class AuthFilter implements GlobalFilter, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(AuthFilter.class);

    private static final String INTERNAL_TOKEN = requireInternalToken();

    private static String requireInternalToken() {
        String token = System.getenv("INTERNAL_TOKEN");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("INTERNAL_TOKEN 未配置，拒绝启动");
        }
        return token;
    }

    private final ReactiveStringRedisTemplate redis;
    private final WebClient userService;

    public AuthFilter(ReactiveStringRedisTemplate redis, WebClient.Builder webClientBuilder) {
        this.redis = redis;
        this.userService = webClientBuilder.baseUrl("http://user-service").build();
    }

    /** 必须和 user-service 的 JwtHelper 用同一个 JWT_SECRET，否则验签失败 */
    private static final byte[] SECRET = requireSecret().getBytes(java.nio.charset.StandardCharsets.UTF_8);

    private static String requireSecret() {
        String secret = System.getenv("JWT_SECRET");
        if (secret == null || secret.isBlank() || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET 未配置或长度不足 32，拒绝启动；请在 .env 或环境变量中设置");
        }
        return secret;
    }

    /** 登录和注册不需要 token */
    private static final List<String> WHITE_LIST = List.of(
            "/api/auth/login",
            "/api/auth/register"
    );

    // [注解] @Override：实现网关过滤器/拦截器或框架接口方法：由 Gateway/Spring MVC 的请求生命周期调用；@Override 让编译器校验签名，避免框架升级后回调未被调用。
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (WHITE_LIST.contains(path)) {
            // 登录/注册也要拿到真实来源 IP，否则锁定会退化成全局按用户名锁
            return chain.filter(exchange.mutate().request(withClientIp(exchange)).build());
        }

        String authorization = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return reject(exchange);
        }

        Claims claims = parseClaims(authorization.substring("Bearer ".length()));
        if (claims == null) {
            return reject(exchange);
        }

        if (requiresAdmin(path) && !"ADMIN".equalsIgnoreCase(claims.role())) {
            return forbidden(exchange);
        }

        // 先读原始头，再构建去掉伪造头的请求；withClientIp 会清空原请求的该头
        String contentOwner = exchange.getRequest().getHeaders().getFirst("X-Content-Owner-Id");
        boolean contentMode = "ADMIN".equalsIgnoreCase(claims.role()) && isValidOwner(contentOwner);
        if (contentMode && isContentModeBlocked(path)) {
            return contentModeForbidden(exchange);
        }

        // 目标 owner 必须存在且未禁用；校验失败直接拒绝，避免孤儿内容
        Mono<Boolean> ownerAllowed = contentMode
                ? userService.get()
                    .uri("/api/internal/users/{id}/active", contentOwner.trim())
                    .header("X-Internal-Token", INTERNAL_TOKEN)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                    .map(body -> Integer.valueOf(0).equals(body.get("code"))
                            && Boolean.TRUE.equals(body.get("data")))
                    .timeout(Duration.ofSeconds(2))
                    .onErrorResume(e -> {
                        LOG.warn("校验内容模式目标用户失败 owner={}", contentOwner, e);
                        return Mono.just(false);
                    })
                : Mono.just(true);

        return ownerAllowed.flatMap(allowed -> {
            if (!allowed) {
                return contentOwnerInvalid(exchange);
            }
            ServerHttpRequest newRequest = withIdentity(exchange, claims, contentOwner);
            // 版本号由 user-service 在禁用/改角色时递增；查不到/Redis 异常一律拒绝，避免旧 token 越权
            return redis.opsForValue().get("auth:ver:" + claims.userId())
                    .defaultIfEmpty("")
                    .flatMap(version -> {
                        if (version.isBlank() || !version.equals(String.valueOf(claims.version()))) {
                            return reject(exchange);
                        }
                        return chain.filter(exchange.mutate().request(newRequest).build());
                    })
                    .onErrorResume(e -> {
                        LOG.warn("检查 token 版本失败，拒绝请求 userId={}", claims.userId(), e);
                        return reject(exchange);
                    });
        });
    }

    private ServerHttpRequest withIdentity(ServerWebExchange exchange, Claims claims, String contentOwner) {
        ServerHttpRequest base = withClientIp(exchange);
        ServerHttpRequest.Builder builder = base.mutate()
                .header("X-User-Id", String.valueOf(claims.userId()))
                .header("X-User-Role", claims.role());
        if ("ADMIN".equalsIgnoreCase(claims.role()) && isValidOwner(contentOwner)) {
            builder.header("X-Content-Owner-Id", contentOwner.trim());
        } else {
            builder.headers(headers -> headers.remove("X-Content-Owner-Id"));
        }
        return builder.build();
    }

    private record Claims(Long userId, String role, int version) {
    }

    /** 验签并取出用户 id/角色，任何一步失败都返回 null */
    private Claims parseClaims(String token) {
        try {
            JWT jwt = JWTUtil.parseToken(token);
            if (!"HS256".equals(String.valueOf(jwt.getHeader("alg")))) {
                return null;
            }
            if (!JWTUtil.verify(token, JWTSignerUtil.hs256(SECRET))) {
                return null;
            }
            Object userId = jwt.getPayload("userId");
            Object expireAt = jwt.getPayload("exp");
            if (userId == null || expireAt == null) {
                return null;
            }
            long now = System.currentTimeMillis() / 1000;
            if (Long.parseLong(expireAt.toString()) < now) {
                return null;
            }
            Object role = jwt.getPayload("role");
            Object version = jwt.getPayload("ver");
            return new Claims(Long.parseLong(userId.toString()),
                    role == null ? "STUDENT" : role.toString(),
                    version == null ? 0 : Integer.parseInt(version.toString()));
        } catch (Exception e) {
            // token 格式不对、被改过、过期，都在这里兜住
            return null;
        }
    }

    /** 这些外部 AI/考核方案入口会消耗额度或改课程配置，只允许管理员 */
    private boolean requiresAdmin(String path) {
        // 仅全局配置和用户管理；普通课程/资料/题目是用户自己的数据，按 user_id 隔离
        return path.startsWith("/api/ai/admin/")
                || path.startsWith("/api/admin/")
                // 题库导入/模板是内容维护能力，普通学生只做题、不批量灌题
                || path.startsWith("/api/questions/import")
                || path.startsWith("/api/questions/template");
    }

    /** 内容模式只面向课程/资料/知识点/题目/真题，练习与统计仍走管理员自己的数据 */
    private boolean isContentModeBlocked(String path) {
        return path.startsWith("/api/review/")
                || path.equals("/api/review")
                || path.startsWith("/api/quizzes/")
                || path.equals("/api/quizzes")
                || path.startsWith("/api/insight/")
                || path.equals("/api/insight");
    }

    private Mono<Void> contentOwnerInvalid(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":2004,\"message\":\"内容模式目标用户不存在或已禁用\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private Mono<Void> contentModeForbidden(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":2003,\"message\":\"内容模式下不能使用练习/统计，请先退出内容模式\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private Mono<Void> forbidden(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":2002,\"message\":\"只有管理员可以执行这个操作\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private boolean isValidOwner(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            return Long.parseLong(value.trim()) > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private ServerHttpRequest withClientIp(ServerWebExchange exchange) {
        String clientIp = exchange.getRequest().getRemoteAddress() == null
                ? "unknown"
                : exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
        return exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
                    headers.remove("X-Content-Owner-Id");
                    headers.remove("X-Forwarded-For");
                })
                .header("X-Forwarded-For", clientIp)
                .build();
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String body = "{\"code\":2001,\"message\":\"未登录或登录已过期\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    // [注解] @Override：实现网关过滤器/拦截器或框架接口方法：由 Gateway/Spring MVC 的请求生命周期调用；@Override 让编译器校验签名，避免框架升级后回调未被调用。
    @Override
    public int getOrder() {
        // 数字越小越先执行，要在路由转发之前
        return -100;
    }
}

package com.studyloop.user.util;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;

/**
 * 生成和解析 token。
 * <p>
 * 用 Hutool 的 JWT，不引 spring-security：这里只需要"签一个串、验一个串"，
 * 引一整套安全框架反而要看很多配置。
 * <p>
 * SECRET 放在这里只是为了入门简单，真实项目要放到配置文件或环境变量里。
 */
public class JwtHelper {

    /**
     * 签名密钥。两个服务必须用同一个 JWT_SECRET，否则网关验签必然失败；
     * 未配置或长度不足时直接拒绝启动，不再回退仓库默认值。
     */
    private static final String SECRET_TEXT = requireSecret();

    private static String requireSecret() {
        String secret = System.getenv("JWT_SECRET");
        if (secret == null || secret.isBlank() || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET 未配置或长度不足 32，拒绝启动；请在 .env 或环境变量中设置");
        }
        return secret;
    }

    private static final byte[] SECRET = SECRET_TEXT.getBytes(java.nio.charset.StandardCharsets.UTF_8);

    /** token 有效期：7 天 */
    public static final long EXPIRE_SECONDS = 7 * 24 * 60 * 60L;

    private JwtHelper() {
    }

    /** 兼容旧调用：默认学生 */
    public static String create(Long userId) {
        return create(userId, "STUDENT");
    }

    /** 兼容旧调用：版本 0（老 token 也按 0 处理） */
    public static String create(Long userId, String role) {
        return create(userId, role, 0);
    }

    /** 把用户 id、角色和 token 版本写进 token；网关会检查版本 */
    public static String create(Long userId, String role, int tokenVersion) {
        long expireAt = System.currentTimeMillis() / 1000 + EXPIRE_SECONDS;
        return JWT.create()
                .setPayload("userId", userId)
                .setPayload("role", role == null || role.isBlank() ? "STUDENT" : role)
                .setPayload("ver", tokenVersion)
                .setPayload("exp", expireAt)
                .setKey(SECRET)
                .sign();
    }

    /** 校验签名，签名不对或过期都返回 false */
    public static boolean verify(String token) {
        try {
            cn.hutool.jwt.JWT jwt = cn.hutool.jwt.JWTUtil.parseToken(token);
            if (!"HS256".equals(String.valueOf(jwt.getHeader("alg")))) {
                return false;
            }
            if (!cn.hutool.jwt.JWTUtil.verify(token, JWTSignerUtil.hs256(SECRET))) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        Long expireAt = getExpireAt(token);
        return expireAt != null && expireAt > System.currentTimeMillis() / 1000;
    }

    /** 取出 userId，取不到返回 null */
    public static Long getUserId(String token) {
        Object value = cn.hutool.jwt.JWTUtil.parseToken(token).getPayload("userId");
        if (value == null) {
            return null;
        }
        return Long.valueOf(value.toString());
    }

    private static Long getExpireAt(String token) {
        Object value = cn.hutool.jwt.JWTUtil.parseToken(token).getPayload("exp");
        if (value == null) {
            return null;
        }
        return Long.valueOf(value.toString());
    }
}

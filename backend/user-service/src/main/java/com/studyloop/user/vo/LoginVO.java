package com.studyloop.user.vo;

import lombok.Data;

/**
 * 登录成功后返回给前端的内容。
 * <p>
 * 注意这里没有 password 字段，避免不小心把密码返回出去。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class LoginVO {

    private String token;
    private Long userId;
    private String username;
    private String nickname;

    /** STUDENT / ADMIN，前端据此决定显不显示管理入口 */
    private String role;
}

package com.studyloop.user.vo;

import lombok.Data;

// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class ProfileVO {

    private Long userId;
    private String username;
    private String nickname;
    private String email;
    private String avatar;
    private String role;
}

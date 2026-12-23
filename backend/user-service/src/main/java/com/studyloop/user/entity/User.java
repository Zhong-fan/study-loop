package com.studyloop.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表。
 * <p>
 * password 存的是 BCrypt 加密后的串，不是明文，
 * 所以数据库里永远看不到用户真实密码。
 */
// [注解] @Data：Lombok 编译期生成访问器/equals/hashCode/toString：与 @TableName、@TableId 配合承载当前服务表记录；实体不承担业务规则，也不用于跨服务直连。
@Data
// [注解] @TableName：MyBatis-Plus 实体表映射：把 Java 实体绑定到当前服务 schema 的物理表；每个服务只拥有自己的表，服务间通过 HTTP/Feign 交互，不跨服务做数据库 JOIN。
@TableName("sys_user")
public class User {

    // [注解] @TableId：MyBatis-Plus 主键映射：按 type 选择主键生成策略（常见 IdType.AUTO 由数据库自增并在插入后回填），Service 不手工维护 id。
    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String nickname;

    private String email;

    /** 头像地址/对象键，可为空 */
    private String avatar;

    /** STUDENT 学习者 / ADMIN 管理员（部署与账号维护） */
    private String role;

    private LocalDateTime createdAt;

    /** 0 正常，1 已禁用 */
    private Integer deleted;

    /** token 版本，禁用/改角色时递增；JWT 的 ver 必须与它一致 */
    private Integer tokenVersion;
}

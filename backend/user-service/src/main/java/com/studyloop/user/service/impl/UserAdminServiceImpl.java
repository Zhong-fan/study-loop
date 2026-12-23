package com.studyloop.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import com.studyloop.user.service.TokenVersionService;
import com.studyloop.user.service.UserAdminService;
import com.studyloop.user.vo.UserVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class UserAdminServiceImpl implements UserAdminService {
    private final UserMapper userMapper;
    private final TokenVersionService tokenVersions;

    public UserAdminServiceImpl(UserMapper userMapper, TokenVersionService tokenVersions) {
        this.userMapper = userMapper; this.tokenVersions = tokenVersions;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public List<UserVO> users() {
        requireAdmin();
        List<UserVO> result = new ArrayList<>();
        for (User user : userMapper.selectList(new QueryWrapper<User>().orderByAsc("id"))) {
            UserVO vo = new UserVO();
            vo.setId(user.getId()); vo.setUsername(user.getUsername()); vo.setNickname(user.getNickname());
            vo.setRole(user.getRole()); vo.setCreatedAt(user.getCreatedAt()); vo.setDeleted(user.getDeleted());
            result.add(vo);
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public void setStatus(Long id, int deleted) {
        requireAdmin();
        User user = userMapper.selectById(id);
        if (user == null) throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        if ("ADMIN".equals(user.getRole())) throw new BizException(ErrorCode.BUSINESS_ERROR, "不能禁用管理员自己");
        user.setDeleted(deleted == 0 ? 0 : 1);
        tokenVersions.bump(user);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public void setRole(Long id, String role) {
        requireAdmin();
        String normalized = role == null ? "" : role.trim().toUpperCase();
        if (!"STUDENT".equals(normalized) && !"ADMIN".equals(normalized)) throw new BizException(ErrorCode.PARAM_ERROR, "角色只能是 STUDENT 或 ADMIN");
        User user = userMapper.selectById(id);
        if (user == null) throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        if (id.equals(UserContext.requireUserId())) throw new BizException(ErrorCode.BUSINESS_ERROR, "不能修改自己的角色");
        user.setRole(normalized);
        tokenVersions.bump(user);
    }

    private void requireAdmin() {
        User user = userMapper.selectById(UserContext.requireUserId());
        if (user == null || !"ADMIN".equals(user.getRole())) throw new BizException(ErrorCode.FORBIDDEN, "需要管理员权限");
    }
}

package com.studyloop.user.service.impl;

import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import com.studyloop.user.service.InternalUserService;
import org.springframework.stereotype.Service;

// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class InternalUserServiceImpl implements InternalUserService {
    private final UserMapper userMapper;
    public InternalUserServiceImpl(UserMapper userMapper) { this.userMapper = userMapper; }
    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public boolean isActive(Long id) {
        User user = userMapper.selectById(id);
        return user != null && !Integer.valueOf(1).equals(user.getDeleted());
    }
    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public boolean isAdmin(Long id) {
        User user = userMapper.selectById(id);
        return user != null && "ADMIN".equals(user.getRole()) && !Integer.valueOf(1).equals(user.getDeleted());
    }
}

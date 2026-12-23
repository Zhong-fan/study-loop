package com.studyloop.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.user.entity.User;
import com.studyloop.user.mapper.UserMapper;
import com.studyloop.user.service.ProfileService;
import com.studyloop.user.vo.ProfileVO;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;
import java.util.Map;

// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class ProfileServiceImpl implements ProfileService {
    private final UserMapper userMapper;

    public ProfileServiceImpl(UserMapper userMapper) { this.userMapper = userMapper; }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public ProfileVO get() { return toVO(findSelf()); }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public ProfileVO update(Map<String, String> body) {
        User user = findSelf();
        String nickname = body.get("nickname");
        String email = body.get("email");
        if (nickname != null) {
            nickname = nickname.trim();
            if (nickname.isEmpty() || nickname.length() > 30) {
                throw new BizException(ErrorCode.PARAM_ERROR, "昵称长度需为 1-30 个字符");
            }
            user.setNickname(nickname);
        }
        if (email != null) {
            email = email.trim();
            if (!email.isEmpty() && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                throw new BizException(ErrorCode.PARAM_ERROR, "邮箱格式不正确");
            }
            if (!email.isEmpty()) {
                Long count = userMapper.selectCount(new QueryWrapper<User>().eq("email", email).ne("id", user.getId()));
                if (count != null && count > 0) throw new BizException(ErrorCode.PARAM_ERROR, "邮箱已被使用");
            }
            user.setEmail(email.isEmpty() ? null : email);
        }
        try { userMapper.updateById(user); }
        catch (org.springframework.dao.DuplicateKeyException e) { throw new BizException(ErrorCode.PARAM_ERROR, "邮箱已被使用"); }
        return toVO(user);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override public ProfileVO uploadAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "请选择头像文件");
        if (file.getSize() > 2 * 1024 * 1024) throw new BizException(ErrorCode.PARAM_ERROR, "头像不能超过 2MB");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!"image/jpeg".equals(type) && !"image/png".equals(type)) throw new BizException(ErrorCode.PARAM_ERROR, "头像仅支持 JPG 或 PNG");
        User user = findSelf();
        try {
            user.setAvatar("data:" + type + ";base64," + Base64.getEncoder().encodeToString(file.getBytes()));
            userMapper.updateById(user);
            return toVO(user);
        } catch (Exception e) { throw new BizException(ErrorCode.SYSTEM_ERROR, "头像保存失败"); }
    }

    private User findSelf() {
        User user = userMapper.selectById(UserContext.requireUserId());
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        return user;
    }

    private ProfileVO toVO(User user) {
        ProfileVO vo = new ProfileVO();
        vo.setUserId(user.getId()); vo.setUsername(user.getUsername()); vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail()); vo.setAvatar(user.getAvatar()); vo.setRole(user.getRole());
        return vo;
    }
}

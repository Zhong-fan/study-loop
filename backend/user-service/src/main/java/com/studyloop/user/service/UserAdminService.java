package com.studyloop.user.service;

import com.studyloop.user.vo.UserVO;
import java.util.List;

public interface UserAdminService {
    List<UserVO> users();
    void setStatus(Long id, int deleted);
    void setRole(Long id, String role);
}

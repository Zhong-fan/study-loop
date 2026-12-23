package com.studyloop.user.service;

import com.studyloop.user.vo.ProfileVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

public interface ProfileService {
    ProfileVO get();
    ProfileVO update(Map<String, String> body);
    ProfileVO uploadAvatar(MultipartFile file);
}

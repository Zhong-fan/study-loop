package com.studyloop.user.service;

public interface InternalUserService {
    boolean isActive(Long id);
    boolean isAdmin(Long id);
}

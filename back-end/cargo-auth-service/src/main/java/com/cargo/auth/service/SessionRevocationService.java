package com.cargo.auth.service;

import java.util.List;

/**
 * 用户登录会话批量撤销服务
 */
public interface SessionRevocationService {
    void revokeUsers(List<Long> userIds);
}

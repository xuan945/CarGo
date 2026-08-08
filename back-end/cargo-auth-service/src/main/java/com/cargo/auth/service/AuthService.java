package com.cargo.auth.service;

import com.cargo.auth.dto.LoginRequest;
import com.cargo.auth.dto.LoginResponse;
import com.cargo.auth.dto.RefreshTokenRequest;
import com.cargo.auth.dto.SwitchTenantRequest;

/** 认证领域用例的边界；HTTP、定时任务或内部 RPC 都应通过该接口复用认证规则。 */
public interface AuthService {
    /** 校验账号和密码后签发令牌对。 */
    LoginResponse login(LoginRequest request);
    /** 校验 refresh token 并轮换令牌对。 */
    LoginResponse refresh(RefreshTokenRequest request);
    /** 校验成员关系并签发目标租户上下文的新令牌。 */
    LoginResponse switchTenant(SwitchTenantRequest request);
}

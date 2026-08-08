package com.cargo.auth.dto;

/** 供受信服务检索租户内账号的最小公开资料，不包含认证敏感字段。 */
public record InternalTenantUserResponse(long id, String username, String fullName, String status) { }

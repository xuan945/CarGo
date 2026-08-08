package com.cargo.auth.dto;

/** 普通用户创建结果，tenantId 为空表示尚未分配租户 */
public record CreatedTenantUserResponse(long userId, Long tenantId, String username, String fullName) { }

package com.cargo.auth.dto;

/** 创建租户管理员后的最小受信响应，不包含密码或密码哈希。 */
public record CreatedTenantAdminResponse(long userId, long tenantId, String username) { }

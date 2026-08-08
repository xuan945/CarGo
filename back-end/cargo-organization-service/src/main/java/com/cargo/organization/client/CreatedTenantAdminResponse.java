package com.cargo.organization.client;

/** 认证服务创建租户管理员后的最小响应。 */
public record CreatedTenantAdminResponse(long userId, long tenantId, String username) { }

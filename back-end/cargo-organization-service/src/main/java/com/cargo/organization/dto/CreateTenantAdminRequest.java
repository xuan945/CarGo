package com.cargo.organization.dto;

/** 组织服务发往认证服务的受信租户管理员创建请求。 */
public record CreateTenantAdminRequest(long tenantId, String username, String password) { }

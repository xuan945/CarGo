package com.cargo.permission.dto;

import jakarta.validation.constraints.Positive;

/** 认证服务查询用户是否拥有当前租户超级管理员角色的受信请求。 */
public record TenantSuperAdminCheckRequest(@Positive long tenantId, @Positive long userId) { }

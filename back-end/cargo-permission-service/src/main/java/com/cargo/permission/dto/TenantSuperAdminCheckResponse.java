package com.cargo.permission.dto;

/** 当前用户在当前租户是否具有生效的 TENANT_SUPER_ADMIN 角色。 */
public record TenantSuperAdminCheckResponse(boolean allowed) { }

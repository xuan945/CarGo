package com.cargo.organization.dto;

/** 权限配置器展示租户成员时使用的账号最小资料。 */
public record TenantUserSummaryResponse(long id, String username, String fullName, String status) { }

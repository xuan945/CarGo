package com.cargo.organization.dto;

/** 平台创建普通用户后的安全摘要 */
public record CreatedTenantUserResponse(long userId, Long tenantId, String username, String fullName) { }

package com.cargo.organization.dto;

/** 租户开通结果；管理员密码绝不在响应中返回。 */
public record TenantProvisionResponse(
        long tenantId, String tenantCode, String tenantName, String status,
        long rootOrganizationId, long adminUserId, long tenantAdminRoleId
) { }

package com.cargo.organization.dto;

/** 租户与用户平台页面的租户选项 */
public record TenantSummaryResponse(long id, String tenantCode, String name, String tenantType, String status) { }

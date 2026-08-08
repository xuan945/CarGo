package com.cargo.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 平台超级管理员创建租户及首个租户管理员的请求。 */
public record CreateTenantRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{2,64}") String tenantCode,
        @NotBlank @Size(max = 128) String tenantName,
        @Positive long adminUserId
) { }

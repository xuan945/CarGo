package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/** POST /api/v1/auth/switch-tenant 请求，不对应数据库表 */
public record SwitchTenantRequest(@NotBlank String refreshToken, @Positive long tenantId) { }

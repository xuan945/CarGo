package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 组织服务创建租户管理员时使用的受信请求，不会写入审计日志。 */
public record CreateTenantAdminRequest(
        @NotNull @Positive Long tenantId,
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Size(min = 8, max = 128) String password
) { }

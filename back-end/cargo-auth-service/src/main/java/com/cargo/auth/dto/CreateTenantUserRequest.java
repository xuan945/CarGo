package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 受信接口创建或加入租户的普通用户请求 */
public record CreateTenantUserRequest(
        @Positive Long tenantId,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_.-]{3,64}") String username,
        @NotBlank @Size(max = 64) String fullName,
        @NotBlank @Size(min = 8, max = 128) String password
) { }

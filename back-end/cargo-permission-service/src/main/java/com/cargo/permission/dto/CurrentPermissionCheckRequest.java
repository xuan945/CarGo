package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;

/** 当前登录用户的前端体验层权限校验请求。 */
public record CurrentPermissionCheckRequest(
        @NotBlank String permissionCode,
        Long organizationId
) { }

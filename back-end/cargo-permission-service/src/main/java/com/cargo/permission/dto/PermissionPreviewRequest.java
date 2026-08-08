package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 权限预览接口 POST /api/v1/permissions/preview 的请求 DTO，不写入数据库。 */
public record PermissionPreviewRequest(
        @NotNull Long userId,
        Long organizationId,
        @NotBlank String resourceType,
        @NotBlank String action
) { }

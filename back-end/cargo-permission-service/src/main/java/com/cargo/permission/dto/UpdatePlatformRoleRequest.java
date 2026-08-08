package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 平台角色模板编辑请求；角色编码创建后保持不变。 */
public record UpdatePlatformRoleRequest(
        @NotBlank @Size(max = 128) String name,
        @Size(max = 512) String description,
        @NotBlank String status,
        @NotNull Long version
) { }

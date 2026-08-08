package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 平台业务建模器创建不可编辑角色模板的请求 DTO
 *
 * 本 DTO 不对应数据库表
 */
public record CreatePlatformRoleRequest(
        @NotBlank @Size(max=64) String code,
        @NotBlank @Size(max=128) String name,
        @Size(max=512) String description
) { }

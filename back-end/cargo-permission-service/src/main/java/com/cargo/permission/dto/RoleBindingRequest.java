package com.cargo.permission.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 用户组织角色绑定请求 DTO
 *
 * 本 DTO 不对应数据库表，tenantId 从 JWT 获取
 */
public record RoleBindingRequest(@NotNull Long userId, @NotNull Long organizationId, @NotNull Long roleId) { }

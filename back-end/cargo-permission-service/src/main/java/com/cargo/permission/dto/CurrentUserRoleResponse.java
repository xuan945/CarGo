package com.cargo.permission.dto;

/** 当前登录用户在当前租户内的有效角色摘要。 */
public record CurrentUserRoleResponse(
        long roleId,
        long organizationId,
        String roleName,
        String scopeType
) { }

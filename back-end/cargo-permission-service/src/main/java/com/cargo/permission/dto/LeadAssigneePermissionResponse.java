package com.cargo.permission.dto;

import java.util.List;

/** 线索负责人候选人的有效跟进权限与角色摘要。 */
public record LeadAssigneePermissionResponse(
        long userId,
        boolean canFollow,
        List<CurrentUserRoleResponse> roles
) { }

package com.cargo.permission.dto;

import jakarta.validation.constraints.Positive;

/**
 * 新租户首个管理员的平台角色初始化请求。
 *
 * 仅供组织服务在租户开通完成根组织成员关系后调用。
 */
public record PlatformTenantAdministratorBindingRequest(
        @Positive long tenantId,
        @Positive long userId,
        @Positive long organizationId
) { }

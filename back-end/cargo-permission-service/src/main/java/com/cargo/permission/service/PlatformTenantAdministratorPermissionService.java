package com.cargo.permission.service;

/**
 * 平台级租户管理员权限初始化服务。
 *
 * 为新租户引用统一的平台角色，并在该租户维度生成其资源动作授权策略。
 */
public interface PlatformTenantAdministratorPermissionService {

    /**
     * 初始化指定租户的平台级租户管理员全量资源权限并绑定根组织成员。
     * 返回被初始化的平台角色 ID。
     */
    long initializeAndBind(long tenantId, long userId, long organizationId);
}

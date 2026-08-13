package com.cargo.permission.service;

import java.util.Set;

/**
 * 权限中心受信身份查询业务接口
 *
 * 统一判断平台超级管理员、租户超级管理员和权限管理员固定边界。
 */
public interface InternalPermissionIdentityService {

    boolean isPlatformSuperAdministrator(Long userId);

    Set<Long> getConfiguredPlatformSuperAdministratorIds();

    boolean isTenantSuperAdministrator(long tenantId, long userId);

    boolean isPermissionAdministrator(long tenantId, long userId);
}

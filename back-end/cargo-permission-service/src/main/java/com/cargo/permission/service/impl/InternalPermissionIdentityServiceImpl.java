package com.cargo.permission.service.impl;

import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.InternalPermissionIdentityService;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 权限中心受信身份查询业务实现
 *
 * 平台身份同时识别部署白名单和平台角色绑定，租户身份读取当前租户角色绑定。
 */
@Service
public class InternalPermissionIdentityServiceImpl implements InternalPermissionIdentityService {
    private final PermissionProperties permissionProperties;
    private final PermissionConfigurationRepository configurationRepository;

    /**
     * 创建权限中心受信身份查询服务
     */
    public InternalPermissionIdentityServiceImpl(
            PermissionProperties permissionProperties,
            PermissionConfigurationRepository configurationRepository
    ) {
        this.permissionProperties = permissionProperties;
        this.configurationRepository = configurationRepository;
    }

    /**
     * 判断用户是否为平台超级管理员
     */
    @Override
    public boolean isPlatformSuperAdministrator(Long userId) {
        if (userId == null) {
            return false;
        }
        return configurationRepository.countPlatformAdministrator(userId) > 0
                || configuredPlatformIds().contains(userId);
    }

    /**
     * 返回部署配置中的平台超级管理员账号
     */
    @Override
    public Set<Long> getConfiguredPlatformSuperAdministratorIds() {
        return Set.copyOf(configuredPlatformIds());
    }

    /**
     * 判断用户是否为当前租户超级管理员
     */
    @Override
    public boolean isTenantSuperAdministrator(long tenantId, long userId) {
        return configurationRepository.countTenantAdministrator(tenantId, userId) > 0;
    }

    /**
     * 判断用户是否具有权限配置器固定管理员身份
     */
    @Override
    public boolean isPermissionAdministrator(long tenantId, long userId) {
        return isPlatformSuperAdministrator(userId)
                || isTenantSuperAdministrator(tenantId, userId);
    }

    /**
     * 安全读取可为空的平台管理员部署白名单
     */
    private Set<Long> configuredPlatformIds() {
        Set<Long> configuredIds = permissionProperties.platformSuperAdminUserIds();
        return configuredIds == null ? Set.of() : configuredIds;
    }
}

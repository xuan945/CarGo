package com.cargo.permission.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.casbin.CasbinPolicyReloader;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.repository.PermissionRoleRepository;
import com.cargo.permission.service.PlatformTenantAdministratorPermissionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台级租户管理员授权策略初始化实现。
 *
 * 平台角色本身不复制为租户角色；role_permission 以租户维度保存该角色在当前租户的全量资源动作策略。
 */
@Service
public class PlatformTenantAdministratorPermissionServiceImpl
        implements PlatformTenantAdministratorPermissionService {
    private static final String ROLE_CODE = "TENANT_SUPER_ADMIN";

    private final PermissionRoleRepository roleRepository;
    private final PermissionConfigurationRepository configurationRepository;
    private final CasbinPolicyReloader casbinPolicyReloader;

    /** 创建平台级租户管理员授权初始化服务。 */
    public PlatformTenantAdministratorPermissionServiceImpl(
            PermissionRoleRepository roleRepository,
            PermissionConfigurationRepository configurationRepository,
            CasbinPolicyReloader casbinPolicyReloader
    ) {
        this.roleRepository = roleRepository;
        this.configurationRepository = configurationRepository;
        this.casbinPolicyReloader = casbinPolicyReloader;
    }

    /** 为新租户写入平台级租户管理员全量权限，并同步绑定首个管理员。 */
    @Override
    @Transactional
    public long initializeAndBind(long tenantId, long userId, long organizationId) {
        PermissionRole role = roleRepository.findActivePlatformRoleByCode(ROLE_CODE)
                .orElseThrow(() -> new BusinessException(
                        "PLATFORM_ROLE_NOT_FOUND",
                        "平台级租户管理员角色未配置",
                        HttpStatus.CONFLICT
                ));

        // 重试开通时用最新资源目录重建该租户的管理员全量授权，避免留下过期策略
        configurationRepository.deleteRolePermissions(tenantId, role.getId());
        configurationRepository.insertAllRolePermissions(tenantId, role.getId());
        configurationRepository.insertProjectedBinding(tenantId, userId, organizationId, role.getId());
        casbinPolicyReloader.reloadAfterCommit();
        return role.getId();
    }
}

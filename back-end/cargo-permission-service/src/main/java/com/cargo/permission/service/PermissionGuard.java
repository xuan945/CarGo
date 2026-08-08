package com.cargo.permission.service;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.token.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 权限中心自身管理接口的授权守卫
 *
 * 平台超级管理员使用不可由目录修改的内置身份放行，其他用户统一交给
 * jCasbin 授权服务决策，避免角色、策略和图谱接口只校验登录状态。
 */
@Service
public class PermissionGuard {
    private final AuthorizationService authorizationService;
    private final PermissionProperties permissionProperties;
    private final PermissionConfigurationRepository configurationRepository;

    /**
     * 创建权限中心管理接口守卫
     * 注入授权决策服务和平台超级管理员配置
     */
    public PermissionGuard(
            AuthorizationService authorizationService,
            PermissionProperties permissionProperties,
            PermissionConfigurationRepository configurationRepository
    ) {
        this.authorizationService = authorizationService;
        this.permissionProperties = permissionProperties;
        this.configurationRepository = configurationRepository;
    }

    /**
     * 要求当前用户具备指定权限
     * 未匹配策略时使用统一的 POLICY_DENIED 错误拒绝请求
     */
    public void require(CurrentUser currentUser, String permissionCode, Long organizationId) {
        if (isPlatformSuperAdmin(currentUser)) {
            return;
        }

        int separator = permissionCode.indexOf(':');
        String resourceType = separator < 0 ? permissionCode : permissionCode.substring(0, separator);
        String actionCode = separator < 0 ? permissionCode : permissionCode.substring(separator + 1);
        AuthorizationCheckResponse decision = authorizationService.check(
                new AuthorizationCheckRequest(
                        currentUser.userId(),
                        currentUser.tenantId(),
                        actionCode.toUpperCase(),
                        resourceType,
                        organizationId
                )
        );
        if (!decision.allowed()) {
            throw new BusinessException(
                    "POLICY_DENIED",
                    "当前用户无权执行该操作",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    /**
     * 判断当前用户是否属于平台超级管理员白名单
     * 该白名单独立于可编辑目录，防止通过策略配置自我提权
     */
    public boolean isPlatformSuperAdmin(CurrentUser currentUser) {
        return configurationRepository.countPlatformAdministrator(currentUser.userId()) > 0
                || (permissionProperties.platformSuperAdminUserIds() != null
                && permissionProperties.platformSuperAdminUserIds().contains(currentUser.userId()));
    }

    /**
     * 权限管理只接受平台超级管理员或当前租户的内置超级管理员。
     * 这是管理平面的固定边界，不能由可编辑 Casbin 策略、前端菜单或目录配置绕过。
     */
    public void requirePermissionAdministrator(CurrentUser currentUser) {
        if (isPlatformSuperAdmin(currentUser)) {
            return;
        }
        if (configurationRepository.countTenantAdministrator(
                currentUser.tenantId(), currentUser.userId()) > 0) {
            return;
        }
        throw new BusinessException(
                "PERMISSION_ADMIN_REQUIRED",
                "权限管理仅允许租户超级管理员或平台超级管理员访问",
                HttpStatus.FORBIDDEN
        );
    }

    /**
     * 要求当前用户是平台超级管理员
     * 平台建模器不能由租户角色授权访问
     */
    public void requirePlatformSuperAdmin(CurrentUser currentUser) {
        if (!isPlatformSuperAdmin(currentUser)) {
            throw new BusinessException(
                    "PLATFORM_SUPER_ADMIN_REQUIRED",
                    "仅平台超级管理员可以访问业务建模器",
                    HttpStatus.FORBIDDEN
            );
        }
    }
}

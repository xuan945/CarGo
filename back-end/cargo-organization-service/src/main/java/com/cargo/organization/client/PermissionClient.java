package com.cargo.organization.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.organization.config.PermissionServiceProperties;
import com.cargo.organization.token.CurrentUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 权限校验内调客户端。
 *
 * 组织服务调用权限中心完成读写授权和角色有效性校验。
 * 权限中心不可用时拒绝操作，避免降级为未鉴权访问。
 */
@Component
public class PermissionClient {
    private final PermissionServiceProperties properties;
    private final RestClient restClient;

    public PermissionClient(PermissionServiceProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    public void requirePermission(
            CurrentUser currentUser,
            String action,
            Long resourceOrganizationId
    ) {
        boolean allowed = isAllowed(currentUser, action, resourceOrganizationId);
        if (!allowed && action.startsWith("sales_lead:")) {
            allowed = isAllowed(currentUser, "lead:" + action.substring("sales_lead:".length()), resourceOrganizationId);
        }
        if (!allowed) {
            throw new BusinessException("PERMISSION_DENIED", "当前用户没有执行该操作的权限", HttpStatus.FORBIDDEN);
        }
    }

    /** 确认调用者是权限中心配置的平台超级管理员，不能通过普通策略替代。 */
    public void requirePlatformSuperAdmin(CurrentUser currentUser) {
        try {
            PlatformSuperAdminCheckResponse response = restClient.post()
                    .uri("/internal/authorization/platform-super-admins/check")
                    .header("X-Internal-Token", properties.internalToken())
                    .body(currentUser.userId())
                    .retrieve()
                    .body(PlatformSuperAdminCheckResponse.class);
            if (response == null || !response.allowed()) {
                throw new BusinessException("PERMISSION_DENIED", "仅平台超级管理员可以创建租户", HttpStatus.FORBIDDEN);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，拒绝执行操作", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 角色绑定属于权限管理平面，仅平台或当前租户超级管理员可操作。 */
    public void requirePermissionAdministrator(CurrentUser currentUser) {
        try {
            TenantAdministratorCheckResponse response = restClient.post()
                    .uri("/internal/authorization/permission-administrators/check")
                    .header("X-Internal-Token", properties.internalToken())
                    .body(new TenantAdministratorCheckRequest(currentUser.tenantId(), currentUser.userId()))
                    .retrieve().body(TenantAdministratorCheckResponse.class);
            if (response == null || !response.allowed()) {
                throw new BusinessException("PERMISSION_DENIED", "权限管理仅允许租户超级管理员或平台超级管理员访问", HttpStatus.FORBIDDEN);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，拒绝执行操作", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 读取需要挂载到每个新租户根组织的平台超级管理员账号 */
    public List<Long> platformSuperAdminUserIds() {
        try {
            Long[] userIds = restClient.get()
                    .uri("/internal/authorization/platform-super-admins")
                    .header("X-Internal-Token", properties.internalToken())
                    .retrieve()
                    .body(Long[].class);
            return userIds == null ? List.of() : List.of(userIds);
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，无法初始化平台管理员", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 初始化平台级租户管理员全量权限并同步绑定新租户根组织成员。 */
    public long initializePlatformTenantAdministratorPermissions(
            long tenantId,
            long userId,
            long organizationId
    ) {
        try {
            Long roleId = restClient.post()
                    .uri("/internal/roles/platform-tenant-super-admin/permissions")
                    .header("X-Internal-Token", properties.internalToken())
                    .body(new PlatformTenantAdministratorBindingRequest(tenantId, userId, organizationId))
                    .retrieve()
                    .body(Long.class);
            if (roleId == null || roleId <= 0) throw new IllegalStateException("角色服务未返回角色 ID");
            return roleId;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，无法初始化租户管理员权限", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /**
     * 查询权限中心是否允许当前用户访问指定组织范围
     */
    public boolean isAllowed(
            CurrentUser currentUser,
            String action,
            Long resourceOrganizationId
    ) {
        try {
            PermissionCheckResponse response = restClient.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.internalToken())
                    .body(new PermissionCheckRequest(
                            currentUser.userId(), currentUser.tenantId(), action,
                            resourceType(action), resourceOrganizationId
                    ))
                    .retrieve()
                    .body(PermissionCheckResponse.class);
            return response != null && response.allowed();
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，拒绝执行操作", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /**
     * 从资源动作编码中提取权限目录资源类型
     */
    private String resourceType(String action) {
        int separatorIndex = action.indexOf(':');
        if (separatorIndex <= 0) {
            throw new IllegalArgumentException("权限动作编码必须使用资源:动作格式");
        }
        return action.substring(0, separatorIndex);
    }

    private record TenantAdministratorCheckRequest(long tenantId, long userId) { }
    private record TenantAdministratorCheckResponse(boolean allowed) { }
    private record PlatformTenantAdministratorBindingRequest(long tenantId, long userId, long organizationId) { }
}

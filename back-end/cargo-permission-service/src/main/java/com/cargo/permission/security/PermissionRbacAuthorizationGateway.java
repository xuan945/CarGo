package com.cargo.permission.security;

import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * 权限服务管理接口的 RBAC 授权网关。
 *
 * 平台建模器和租户权限配置器使用不可由普通策略绕过的固定管理边界；其余资源动作
 * 交给 PermissionGuard 的 Casbin 决策。Controller 只声明动作，不再手工调用守卫。
 */
@Component
public class PermissionRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private static final String PLATFORM_MODELER = "business_model:manage";
    private static final String PERMISSION_ADMINISTRATION = "permission:admin";

    private final AccessTokenVerifier tokenVerifier;
    private final PermissionGuard permissionGuard;

    public PermissionRbacAuthorizationGateway(
            AccessTokenVerifier tokenVerifier,
            PermissionGuard permissionGuard
    ) {
        this.tokenVerifier = tokenVerifier;
        this.permissionGuard = permissionGuard;
    }

    /**
     * 在 Web Filter 中校验后台 JWT
     */
    @Override
    public Object authenticate(String authorizationHeader) {
        return tokenVerifier.verify(authorizationHeader);
    }

    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        CurrentUser user = JwtAuthenticationContext.requirePrincipal(CurrentUser.class);
        if (PLATFORM_MODELER.equals(action)) {
            permissionGuard.requirePlatformSuperAdmin(user);
        } else if (PERMISSION_ADMINISTRATION.equals(action)) {
            permissionGuard.requirePermissionAdministrator(user);
        } else {
            permissionGuard.require(user, action, null);
        }
        return RbacAuthorizationDecision.allowed(user);
    }
}

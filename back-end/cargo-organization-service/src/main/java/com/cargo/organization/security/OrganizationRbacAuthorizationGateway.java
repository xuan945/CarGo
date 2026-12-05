package com.cargo.organization.security;

import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import com.cargo.organization.client.PermissionClient;
import com.cargo.organization.token.AccessTokenVerifier;
import com.cargo.organization.token.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * 组织服务 RBAC 授权网关
 *
 * 将管理端令牌解析为当前用户和激活租户，并执行组织资源动作校验。平台超级管理员
 * 与权限配置管理员等身份专属边界仍使用各自的受信内部校验接口。
 */
@Component
public class OrganizationRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private final AccessTokenVerifier tokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建组织服务授权网关
     */
    public OrganizationRbacAuthorizationGateway(
            AccessTokenVerifier tokenVerifier,
            PermissionClient permissionClient
    ) {
        this.tokenVerifier = tokenVerifier;
        this.permissionClient = permissionClient;
    }

    /**
     * 在 Web Filter 中校验后台 JWT
     */
    @Override
    public Object authenticate(String authorizationHeader) {
        return tokenVerifier.verify(authorizationHeader);
    }

    /**
     * 使用 Filter 建立的身份校验组织资源动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        CurrentUser user = JwtAuthenticationContext.requirePrincipal(CurrentUser.class);
        permissionClient.requirePermission(user, action, null);
        return RbacAuthorizationDecision.allowed(user);
    }
}

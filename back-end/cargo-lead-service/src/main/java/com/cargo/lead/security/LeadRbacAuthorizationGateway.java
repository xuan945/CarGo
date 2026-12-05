package com.cargo.lead.security;

import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import com.cargo.lead.client.PermissionClient;
import com.cargo.lead.token.AccessTokenVerifier;
import org.springframework.stereotype.Component;

/**
 * 线索服务 RBAC 授权网关
 *
 * 负责验证管理端 JWT 并执行销售线索资源动作校验。线索所属组织、用户归属列和
 * 敏感字段遮蔽仍由原有 ABAC 查询与响应映射流程处理。
 */
@Component
public class LeadRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private final AccessTokenVerifier tokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建线索服务授权网关
     */
    public LeadRbacAuthorizationGateway(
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
     * 使用 Filter 建立的身份校验销售线索动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        AccessTokenVerifier.CurrentUser user = JwtAuthenticationContext.requirePrincipal(
                AccessTokenVerifier.CurrentUser.class
        );
        // RBAC 不参与组织树计算，占位组织 ID 不影响 Casbin 租户域决策
        permissionClient.require(user, action, 0L);
        return RbacAuthorizationDecision.allowed(user);
    }
}

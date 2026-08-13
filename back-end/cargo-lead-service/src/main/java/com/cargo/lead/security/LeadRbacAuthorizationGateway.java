package com.cargo.lead.security;

import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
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
public class LeadRbacAuthorizationGateway implements RbacAuthorizationGateway {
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
     * 校验后台令牌及其对应的销售线索动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String authorizationHeader,
            String action,
            boolean externalCustomerAllowed
    ) {
        AccessTokenVerifier.CurrentUser user = tokenVerifier.verify(authorizationHeader);
        // RBAC 不参与组织树计算，占位组织 ID 不影响 Casbin 租户域决策
        permissionClient.require(user, action, 0L);
        return RbacAuthorizationDecision.allowed(user);
    }
}

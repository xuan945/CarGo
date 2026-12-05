package com.cargo.lead.service.impl;

import com.cargo.common.security.AbacDataScopeResolve;
import com.cargo.lead.client.PermissionClient;
import com.cargo.lead.dto.AbacDataScope;
import com.cargo.lead.dto.OrganizationAbacContext;
import com.cargo.lead.token.AccessTokenVerifier;
import org.springframework.stereotype.Service;

/**
 * 销售线索 ABAC 数据范围解析服务
 *
 * 将权限中心返回的组织范围、用户归属字段和列级遮蔽指令统一封装为
 * AbacDataScope，请求级缓存由公共解析切面负责。
 */
@Service
public class LeadAbacDataScopeResolver {
    private final PermissionClient permissionClient;

    /** 创建销售线索 ABAC 数据范围解析服务。 */
    public LeadAbacDataScopeResolver(PermissionClient permissionClient) {
        this.permissionClient = permissionClient;
    }

    /** 解析当前用户的销售线索行列级 ABAC 数据范围。 */
    @AbacDataScopeResolve("lead-service:sales-lead")
    public AbacDataScope resolve(
            AccessTokenVerifier.CurrentUser user,
            OrganizationAbacContext context,
            String requestId,
            String clientIp,
            String userAgent
    ) {
        return permissionClient.resolveDataScope(
                user,
                context,
                requestId,
                clientIp,
                userAgent
        );
    }
}

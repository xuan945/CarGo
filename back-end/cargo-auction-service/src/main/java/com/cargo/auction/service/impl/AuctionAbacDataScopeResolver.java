package com.cargo.auction.service.impl;

import com.cargo.auction.client.OrganizationMembershipClient;
import com.cargo.auction.client.PermissionClient;
import com.cargo.auction.dto.AbacDataScope;
import com.cargo.auction.dto.OrganizationAbacContext;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.AbacDataScopeResolve;
import org.springframework.stereotype.Service;

/**
 * 拍卖 ABAC 数据范围解析服务
 *
 * 拍卖行级权限继承二手车父实体，本服务统一解析 pre_owned_vehicle 范围并由公共
 * Service AOP 在当前请求内缓存。
 */
@Service
public class AuctionAbacDataScopeResolver {
    private final OrganizationMembershipClient organizationMembershipClient;
    private final PermissionClient permissionClient;

    /** 创建拍卖继承范围解析服务。 */
    public AuctionAbacDataScopeResolver(
            OrganizationMembershipClient organizationMembershipClient,
            PermissionClient permissionClient
    ) {
        this.organizationMembershipClient = organizationMembershipClient;
        this.permissionClient = permissionClient;
    }

    /** 解析当前后台用户继承自二手车父实体的 ABAC 行级范围。 */
    @AbacDataScopeResolve("auction-service:pre-owned-vehicle")
    public AbacDataScope resolve(CurrentUser user) {
        OrganizationAbacContext context = organizationMembershipClient.getAbacContext(
                user.tenantId(),
                user.userId()
        );
        if (RbacAuthorizationContext.isPlatformSuperAdmin()) {
            return new AbacDataScope("ALL", context.tenantOrganizationIds(), null, null);
        }
        return permissionClient.resolveInheritedScope(
                user,
                "pre_owned_vehicle",
                context,
                null
        );
    }
}

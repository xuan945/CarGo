package com.cargo.flashsale.service;

import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.AbacDataScopeResolve;
import com.cargo.flashsale.client.OrganizationScopeClient;
import com.cargo.flashsale.client.PermissionClient;
import com.cargo.flashsale.dto.AbacDataScope;
import com.cargo.flashsale.dto.OrganizationAbacContext;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import org.springframework.stereotype.Service;

/**
 * 新车秒杀 ABAC 数据范围解析服务
 *
 * 秒杀活动行级权限继承新车父实体，本服务统一解析 vehicle 范围并由公共 Service
 * AOP 在当前请求内缓存。
 */
@Service
public class FlashSaleAbacDataScopeResolver {
    private final OrganizationScopeClient organizationScopeClient;
    private final PermissionClient permissionClient;

    /** 创建秒杀继承范围解析服务。 */
    public FlashSaleAbacDataScopeResolver(
            OrganizationScopeClient organizationScopeClient,
            PermissionClient permissionClient
    ) {
        this.organizationScopeClient = organizationScopeClient;
        this.permissionClient = permissionClient;
    }

    /** 解析当前后台用户继承自新车父实体的 ABAC 行级范围。 */
    @AbacDataScopeResolve("flash-sale-service:vehicle")
    public AbacDataScope resolve(CurrentUser user) {
        OrganizationAbacContext context = organizationScopeClient.getAbacContext(
                user.tenantId(),
                user.userId()
        );
        if (RbacAuthorizationContext.isPlatformSuperAdmin()) {
            return new AbacDataScope("ALL", context.tenantOrganizationIds(), null, null);
        }
        return permissionClient.resolveInheritedVehicleScope(user, context);
    }
}

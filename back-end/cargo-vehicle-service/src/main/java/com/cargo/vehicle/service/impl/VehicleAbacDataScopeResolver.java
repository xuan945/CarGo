package com.cargo.vehicle.service.impl;

import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.AbacDataScopeResolve;
import com.cargo.vehicle.client.OrganizationScopeClient;
import com.cargo.vehicle.client.PermissionClient;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.dto.OrganizationAbacContext;
import com.cargo.vehicle.token.CurrentUser;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 车辆 ABAC 数据范围解析服务
 *
 * 负责组合组织上下文与权限中心策略，返回同时包含行级组织范围和列级遮蔽指令的
 * AbacDataScope。请求级复用由 AbacDataScopeResolve 切面统一处理。
 */
@Service
public class VehicleAbacDataScopeResolver {
    private final OrganizationScopeClient organizationScopeClient;
    private final PermissionClient permissionClient;

    /** 创建车辆 ABAC 数据范围解析服务。 */
    public VehicleAbacDataScopeResolver(
            OrganizationScopeClient organizationScopeClient,
            PermissionClient permissionClient
    ) {
        this.organizationScopeClient = organizationScopeClient;
        this.permissionClient = permissionClient;
    }

    /** 解析当前请求用户在指定车辆资源上的完整 ABAC 数据范围。 */
    @AbacDataScopeResolve("vehicle-service")
    public AbacDataScope resolve(
            CurrentUser user,
            String resourceType,
            String requestId,
            String clientIp,
            String userAgent
    ) {
        OrganizationAbacContext context = organizationScopeClient.getAbacContext(
                user.tenantId(),
                user.userId()
        );
        if (RbacAuthorizationContext.isPlatformSuperAdmin()) {
            return new AbacDataScope(
                    "TENANT",
                    safe(context.tenantOrganizationIds()),
                    null,
                    null,
                    List.of()
            );
        }
        return permissionClient.resolveDataScope(
                user,
                resourceType,
                context,
                requestId,
                clientIp,
                userAgent
        );
    }

    /** 将可空组织集合转换为不可变空集合。 */
    private List<Long> safe(List<Long> values) {
        return values == null ? List.of() : List.copyOf(values);
    }
}

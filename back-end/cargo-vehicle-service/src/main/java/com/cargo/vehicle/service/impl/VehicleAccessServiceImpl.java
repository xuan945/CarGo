package com.cargo.vehicle.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.client.OrganizationScopeClient;
import com.cargo.vehicle.client.PermissionClient;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.dto.OrganizationAbacContext;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.token.CurrentUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 车辆 RBAC 与 ABAC 联合授权服务
 *
 * RBAC 仅校验当前租户角色动作，ABAC 再按数据行角度解析同组织、祖先、
 * 后代组织以及固定关联用户范围。所有组织集合均从组织服务读取。
 */
@Service
public class VehicleAccessServiceImpl implements VehicleAccessService {
    private final OrganizationScopeClient organizationScopeClient;
    private final PermissionClient permissionClient;

    /** 创建车辆联合授权服务。 */
    public VehicleAccessServiceImpl(
            OrganizationScopeClient organizationScopeClient,
            PermissionClient permissionClient
    ) {
        this.organizationScopeClient = organizationScopeClient;
        this.permissionClient = permissionClient;
    }

    /** 校验集合读取权限并返回后端可信的组织数据范围。 */
    @Override
    public AbacDataScope requireScope(
            CurrentUser user,
            String action,
            String resourceType,
            Long requestedOrganizationId,
            String requestId
    ) {
        return requireScope(user, action, resourceType, requestedOrganizationId, requestId, null, null);
    }

    @Override
    public AbacDataScope requireScope(CurrentUser user, String action, String resourceType, Long requestedOrganizationId,
                                      String requestId, String clientIp, String userAgent) {
        OrganizationAbacContext context = organizationScopeClient.getAbacContext(
                user.tenantId(),
                user.userId()
        );

        PermissionClient.Decision rbacDecision = permissionClient.require(
                user,
                action,
                resourceType,
                context.organizationId()
        );
        AbacDataScope scope;
        if ("PLATFORM_SUPER_ADMIN".equals(rbacDecision.reason())) {
            scope = new AbacDataScope(
                    "TENANT",
                    safe(context.tenantOrganizationIds()),
                    null,
                    null,
                    List.of()
            );
        } else {
            scope = permissionClient.resolveDataScope(
                    user,
                    resourceType,
                    context,
                    requestId,
                    clientIp,
                    userAgent
            );
        }

        // 详情目标可位于当前组织的下级；必须按 ABAC 已解析范围校验，而非直接组织相等
        if (requestedOrganizationId != null && !scope.organizationIds().contains(requestedOrganizationId)) {
            throw denied();
        }
        return scope;
    }

    /** 校验目标车辆是否位于 RBAC 与 ABAC 共同允许的组织范围内。 */
    @Override
    public AbacDataScope requireTarget(
            CurrentUser user,
            String action,
            String resourceType,
            long targetOrganizationId,
            String requestId
    ) {
        AbacDataScope scope = requireScope(user, action, resourceType, null, requestId);
        if (!scope.organizationIds().contains(targetOrganizationId)) {
            throw denied();
        }
        return scope;
    }

    /** 将可空组织集合转换为空集合。 */
    private List<Long> safe(List<Long> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    /** 构造统一的数据范围拒绝错误。 */
    private BusinessException denied() {
        return new BusinessException(
                "POLICY_DENIED",
                "当前用户没有访问目标组织车辆数据的权限",
                HttpStatus.FORBIDDEN
        );
    }
}

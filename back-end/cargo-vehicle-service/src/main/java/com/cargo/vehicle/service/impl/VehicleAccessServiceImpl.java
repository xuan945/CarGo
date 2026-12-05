package com.cargo.vehicle.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.token.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 车辆 ABAC 数据范围授权服务
 *
 * 接口动作 RBAC 已由 Controller 注解切面完成。本服务按数据行角度解析同组织、
 * 祖先、后代组织以及固定关联用户范围，所有组织集合均从组织服务读取。
 */
@Service
public class VehicleAccessServiceImpl implements VehicleAccessService {
    private final VehicleAbacDataScopeResolver scopeResolver;

    /** 创建车辆联合授权服务。 */
    public VehicleAccessServiceImpl(
            VehicleAbacDataScopeResolver scopeResolver
    ) {
        this.scopeResolver = scopeResolver;
    }

    /** 校验集合读取权限并返回后端可信的组织数据范围。 */
    @Override
    public AbacDataScope requireScope(
            CurrentUser user,
            String resourceType,
            Long requestedOrganizationId,
            String requestId
    ) {
        return requireScope(user, resourceType, requestedOrganizationId, requestId, null, null);
    }

    @Override
    public AbacDataScope requireScope(CurrentUser user, String resourceType, Long requestedOrganizationId,
                                      String requestId, String clientIp, String userAgent) {
        AbacDataScope scope = scopeResolver.resolve(
                user, resourceType, requestId, clientIp, userAgent);

        // 详情目标可位于当前组织的下级；必须按 ABAC 已解析范围校验，而非直接组织相等
        if (requestedOrganizationId != null && !scope.organizationIds().contains(requestedOrganizationId)) {
            throw denied();
        }
        return scope;
    }

    /** 校验目标车辆是否位于 ABAC 允许的组织范围内。 */
    @Override
    public AbacDataScope requireTarget(
            CurrentUser user,
            String resourceType,
            long targetOrganizationId,
            String requestId
    ) {
        AbacDataScope scope = requireScope(user, resourceType, null, requestId);
        if (!scope.organizationIds().contains(targetOrganizationId)) {
            throw denied();
        }
        return scope;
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

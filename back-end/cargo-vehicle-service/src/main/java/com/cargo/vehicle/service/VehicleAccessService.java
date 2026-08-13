package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.token.CurrentUser;

/** 车辆管理接口统一解析并校验 ABAC 数据范围。 */
public interface VehicleAccessService {

    /** 校验集合读取权限并返回允许查询的组织集合。 */
    AbacDataScope requireScope(
            CurrentUser user,
            String resourceType,
            Long requestedOrganizationId,
            String requestId
    );

    default AbacDataScope requireScope(CurrentUser user, String resourceType, Long requestedOrganizationId,
                                       String requestId, String clientIp, String userAgent) {
        return requireScope(user, resourceType, requestedOrganizationId, requestId);
    }

    /** 校验单条资源所属组织是否位于当前用户的数据范围。 */
    AbacDataScope requireTarget(
            CurrentUser user,
            String resourceType,
            long targetOrganizationId,
            String requestId
    );
}

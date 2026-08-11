package com.cargo.permission.service;

import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import java.util.List;

/**
 * 授权决策业务接口。
 *
 * 根据权限策略与关系投影返回允许或拒绝，不修改业务服务的真实数据。
 */
public interface AuthorizationService {
    AuthorizationCheckResponse check(AuthorizationCheckRequest request);

    List<Long> findLeadAssigneeUserIds(long tenantId, long organizationId);
}

package com.cargo.auth.service;

import com.cargo.auth.dto.CreateTenantUserRequest;
import com.cargo.auth.dto.CreatedTenantUserResponse;
import com.cargo.auth.dto.InternalTenantUserResponse;
import com.cargo.auth.dto.InternalUserExistenceResponse;
import com.cargo.auth.dto.InternalUserStatusResponse;
import java.util.List;

/**
 * 认证服务受信账号业务接口
 *
 * 管理平台账号创建、租户成员关系和内部账号摘要查询。
 */
public interface InternalUserService {

    CreatedTenantUserResponse createUser(CreateTenantUserRequest request);

    void addUserToTenant(long userId, long tenantId);

    List<InternalTenantUserResponse> getTenantUsers(long tenantId, String keyword, int limit);

    List<InternalTenantUserResponse> searchUsers(String keyword, int limit);

    List<InternalTenantUserResponse> getUserSummaries(List<Long> userIds);

    InternalUserExistenceResponse getExistence(long userId, long tenantId);

    InternalUserStatusResponse getStatus(long userId);
}

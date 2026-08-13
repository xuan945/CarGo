package com.cargo.organization.service;

import com.cargo.organization.dto.InternalMemberScopeResponse;
import com.cargo.organization.dto.InternalOrganizationScopeResponse;
import com.cargo.organization.dto.OrganizationAbacContextResponse;

/**
 * 组织服务受信内部业务接口
 *
 * 提供组织状态、成员范围和权威 ABAC 组织上下文查询。
 */
public interface InternalOrganizationService {

    InternalOrganizationScopeResponse getScope(long organizationId, long tenantId);

    InternalMemberScopeResponse getMemberScope(long organizationId, long userId, long tenantId);

    InternalMemberScopeResponse getDescendantMemberScope(long organizationId, long userId, long tenantId);

    OrganizationAbacContextResponse getAbacContext(long tenantId, long userId);
}

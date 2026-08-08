package com.cargo.organization.dto;

import java.util.List;

/**
 * 组织服务向业务服务返回的受信 ABAC 组织上下文 DTO
 *
 * 本 DTO 不对应数据库表，由用户在当前租户唯一的有效组织成员关系派生。
 *
 * - organizationId：用户直接加入的组织 ID。
 * - ancestorOrganizationIds：从直接上级到根节点排列的祖先组织 ID。
 * - descendantOrganizationIds：当前组织下所有有效后代组织 ID，不包含当前组织。
 * - tenantOrganizationIds：当前租户内所有有效组织 ID。
 */
public record OrganizationAbacContextResponse(
        Long organizationId,
        List<Long> ancestorOrganizationIds,
        List<Long> descendantOrganizationIds,
        List<Long> tenantOrganizationIds
) { }

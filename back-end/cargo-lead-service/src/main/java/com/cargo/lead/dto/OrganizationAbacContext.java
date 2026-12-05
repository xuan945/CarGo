package com.cargo.lead.dto;

import java.util.List;

/**
 * 组织服务返回的线索 ABAC 上下文 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - organizationId：当前用户在激活租户挂载的唯一组织节点。
 * - ancestorOrganizationIds：从当前节点向上的祖先组织 ID。
 * - descendantOrganizationIds：当前节点下的全部后代组织 ID。
 * - tenantOrganizationIds：激活租户内全部有效组织 ID。
 */
public record OrganizationAbacContext(
        Long organizationId,
        List<Long> ancestorOrganizationIds,
        List<Long> descendantOrganizationIds,
        List<Long> tenantOrganizationIds
) { }

package com.cargo.vehicle.dto;

import java.util.List;

/**
 * 车辆服务从组织服务读取的受信组织上下文 DTO
 *
 * 本 DTO 不对应数据库表，组织集合不能由浏览器请求覆盖。
 *
 * - organizationId：用户直接加入的组织 ID。
 * - ancestorOrganizationIds：从直接上级到根节点排列的祖先组织 ID。
 * - descendantOrganizationIds：当前组织下所有有效后代组织 ID。
 * - tenantOrganizationIds：当前租户内所有有效组织 ID。
 */
public record OrganizationAbacContext(
        Long organizationId,
        List<Long> ancestorOrganizationIds,
        List<Long> descendantOrganizationIds,
        List<Long> tenantOrganizationIds
) { }

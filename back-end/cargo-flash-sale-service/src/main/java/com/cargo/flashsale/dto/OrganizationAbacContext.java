package com.cargo.flashsale.dto;

import java.util.List;

/** 组织服务提供的受信 ABAC 上下文。 */
public record OrganizationAbacContext(
        Long organizationId,
        List<Long> ancestorOrganizationIds,
        List<Long> descendantOrganizationIds,
        List<Long> tenantOrganizationIds
) { }

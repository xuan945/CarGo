package com.cargo.lead.dto;

import java.util.List;

/** 权限中心解析并受组织上下文约束的销售线索行级范围。 */
public record AbacDataScope(
        String rowScope,
        List<Long> organizationIds,
        List<Long> userRestrictedOrganizationIds,
        String userField,
        Long userId,
        List<AbacFieldMask> fieldMasks
) {
    public boolean userScoped() { return userField != null && !userField.isBlank(); }

    public boolean requiresUserMatch(long organizationId) {
        return userScoped() && userRestrictedOrganizationIds.contains(organizationId);
    }
}

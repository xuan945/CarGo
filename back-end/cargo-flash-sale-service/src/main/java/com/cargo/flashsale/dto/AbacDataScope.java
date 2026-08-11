package com.cargo.flashsale.dto;

import java.util.List;

/** 由权限中心解析并受组织服务边界约束的活动数据范围。 */
public record AbacDataScope(String rowScope, List<Long> organizationIds, String userField, Long userId) {
    public boolean userScoped() { return userField != null && !userField.isBlank(); }
}

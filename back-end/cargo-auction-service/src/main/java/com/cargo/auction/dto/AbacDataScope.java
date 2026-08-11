package com.cargo.auction.dto;

import java.util.List;

/**
 * 由权限中心解析、并由组织服务上下文约束后的数据行范围
 *
 * - rowScope：当前生效的行级范围类型
 * - organizationIds：允许读取关联车源的组织集合
 */
public record AbacDataScope(String rowScope, List<Long> organizationIds, String userField, Long userId) {
    public boolean userScoped() { return userField != null && !userField.isBlank(); }
}

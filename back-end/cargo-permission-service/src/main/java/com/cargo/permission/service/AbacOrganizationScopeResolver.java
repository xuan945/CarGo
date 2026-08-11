package com.cargo.permission.service;

import java.util.ArrayList;
import java.util.List;

/**
 * 将站在数据行角度定义的组织可见规则转换为当前用户可查询的数据组织集合
 *
 * 本类只处理组织方向，不处理 RBAC、租户边界或列级遮蔽
 */
public final class AbacOrganizationScopeResolver {
    private AbacOrganizationScopeResolver() { }

    /** 根据当前用户组织上下文反向推导可见数据所属组织。 */
    public static Scope resolve(
            long currentOrganizationId,
            List<Long> ancestorOrganizationIds,
            List<Long> descendantOrganizationIds,
            String parentMode,
            String selfMode,
            String childMode
    ) {
        List<Long> organizations = new ArrayList<>();
        List<Long> userRestrictedOrganizations = new ArrayList<>();
        if (!"NONE".equals(selfMode)) {
            addDistinct(organizations, List.of(currentOrganizationId));
            addUserRestricted(userRestrictedOrganizations, selfMode, List.of(currentOrganizationId));
        }
        // 当前用户在数据行组织的子组织时，可见数据来自当前节点的祖先节点
        if (!"NONE".equals(childMode)) {
            addDistinct(organizations, ancestorOrganizationIds);
            addUserRestricted(userRestrictedOrganizations, childMode, ancestorOrganizationIds);
        }
        // 当前用户在数据行组织的父组织时，可见数据来自当前节点的后代节点
        if (!"NONE".equals(parentMode)) {
            addDistinct(organizations, descendantOrganizationIds);
            addUserRestricted(userRestrictedOrganizations, parentMode, descendantOrganizationIds);
        }
        return new Scope(List.copyOf(organizations), List.copyOf(userRestrictedOrganizations));
    }

    /** 仅 USER 模式将相应数据组织标记为需要用户字段匹配。 */
    private static void addUserRestricted(List<Long> target, String mode, List<Long> candidates) {
        if ("USER".equals(mode)) {
            addDistinct(target, candidates);
        }
    }

    /** 按组织服务给出的顺序追加且去重。 */
    private static void addDistinct(List<Long> target, List<Long> candidates) {
        if (candidates == null) {
            return;
        }
        for (Long candidate : candidates) {
            if (candidate != null && !target.contains(candidate)) {
                target.add(candidate);
            }
        }
    }

    /** 当前用户可查询的数据组织以及其中需要用户字段匹配的子集。 */
    public record Scope(List<Long> organizationIds, List<Long> userRestrictedOrganizationIds) { }
}

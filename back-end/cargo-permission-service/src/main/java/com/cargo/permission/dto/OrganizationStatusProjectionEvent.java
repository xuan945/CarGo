package com.cargo.permission.dto;

import java.util.List;

/**
 * 组织状态子树投影事件 DTO
 *
 * 由组织服务 Outbox 发布，不对应数据库表。
 *
 * - eventId：事件幂等标识。
 * - tenantId：事件所属租户。
 * - status：根组织的新状态。
 * - organizationIds：需要先撤销关系的完整子树组织 ID。
 * - memberships：状态变化后仍然有效的成员角色关系。
 */
public record OrganizationStatusProjectionEvent(
        String eventId,
        long tenantId,
        String status,
        List<Long> organizationIds,
        List<Membership> memberships
) {
    /**
     * 状态变化后仍有效的单个成员角色投影
     *
     * - userId：用户 ID。
     * - organizationId：成员所属组织 ID。
     * - roleIds：有效角色 ID。
     */
    public record Membership(long userId, long organizationId, List<Long> roleIds) { }
}

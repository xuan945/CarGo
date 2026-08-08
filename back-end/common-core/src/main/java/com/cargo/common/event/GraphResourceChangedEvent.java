package com.cargo.common.event;

/**
 * 跨服务图资源变化事件 DTO
 *
 * 只包含构建关系图所需的资源、组织、负责人和状态标识，不包含业务明细或敏感字段。
 */
public record GraphResourceChangedEvent(
        String eventId,
        long tenantId,
        String resourceType,
        long resourceId,
        long organizationId,
        Long ownerUserId,
        String status
) { }

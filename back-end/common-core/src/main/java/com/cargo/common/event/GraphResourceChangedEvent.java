package com.cargo.common.event;

/**
 * 跨服务图资源变化事件 DTO
 *
 * 只包含构建关系图所需的资源、组织、负责人和状态标识，不包含业务明细或敏感字段。
 *
 * - eventId：全局唯一事件标识，消费者据此实现幂等投影。
 * - tenantId：资源所属租户，避免跨租户建立关系。
 * - resourceType、resourceId：发生变化的业务资源。
 * - organizationId：资源挂载的组织节点。
 * - ownerUserId：资源直接负责人，允许为空。
 * - status：资源生命周期状态。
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

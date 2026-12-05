package com.cargo.common.event;

/**
 * 跨服务统一审计事件 DTO
 *
 * 事件只携带审计检索所需的最小元数据，不携带密码、令牌、联系方式或业务前后快照。
 *
 * - eventId：全局唯一事件标识，用于消费幂等。
 * - tenantId：审计所属租户。
 * - actorUserId：操作用户；系统任务允许为空。
 * - sourceService：产生审计的服务名。
 * - action：业务动作。
 * - resourceType、resourceId：被操作资源类型与标识。
 * - requestId：请求追踪标识。
 * - outcome：SUCCESS 表示业务动作完成，FAILURE 表示业务动作失败。
 *
 * 本事件是不可变传输对象，不对应任何服务的数据库表。
 */
public record AuditCreatedEvent(
        String eventId,
        long tenantId,
        Long actorUserId,
        String sourceService,
        String action,
        String resourceType,
        String resourceId,
        String requestId,
        String outcome
) { }

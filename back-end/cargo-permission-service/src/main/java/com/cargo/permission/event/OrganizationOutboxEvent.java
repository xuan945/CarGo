package com.cargo.permission.event;

/**
 * 组织服务发布到 RabbitMQ 的 Outbox 事件 DTO。
 *
 * 不对应权限中心数据库表，承载事件信封与原始 JSON 载荷。
 *
 * - eventId：全局唯一事件 ID。
 * - tenantId：事件所属租户。
 * - eventType：领域事件类型。
 * - aggregateType：业务聚合类型。
 * - aggregateId：业务聚合主键。
 * - payload：具体领域事件 JSON。
 */
public class OrganizationOutboxEvent {
    private String eventId;
    private long tenantId;
    private String eventType;
    private String aggregateType;
    private long aggregateId;
    private String payload;
    public OrganizationOutboxEvent() { }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public long getTenantId() { return tenantId; }
    public void setTenantId(long tenantId) { this.tenantId = tenantId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getAggregateType() { return aggregateType; }
    public void setAggregateType(String aggregateType) { this.aggregateType = aggregateType; }
    public long getAggregateId() { return aggregateId; }
    public void setAggregateId(long aggregateId) { this.aggregateId = aggregateId; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
}

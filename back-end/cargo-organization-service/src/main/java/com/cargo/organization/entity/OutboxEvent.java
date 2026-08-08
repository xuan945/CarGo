package com.cargo.organization.entity;

/**
 * Outbox 事件实体，对应数据库表 outbox_event。
 *
 * - eventId：全局唯一事件标识。
 * - tenantId：事件所属租户。
 * - eventType：RabbitMQ 路由键。
 * - aggregateType：业务聚合类型。
 * - aggregateId：业务聚合主键。
 * - payload：JSON 事件载荷。
 */
public class OutboxEvent {
    private String eventId;
    private long tenantId;
    private String eventType;
    private String aggregateType;
    private long aggregateId;
    private String payload;
    public OutboxEvent() { }
    public OutboxEvent(String eventId, long tenantId, String eventType, String aggregateType, long aggregateId, String payload) {
        this.eventId = eventId; this.tenantId = tenantId; this.eventType = eventType;
        this.aggregateType = aggregateType; this.aggregateId = aggregateId; this.payload = payload;
    }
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

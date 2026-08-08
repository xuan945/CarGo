package com.cargo.auth.event;

/**
 * 组织服务 Outbox 事件传输对象
 *
 * 本对象不对应数据库表，只承载认证服务消费所需的事件信封。
 */
public class OrganizationOutboxEvent {
    private String eventId;
    private long tenantId;
    private String eventType;
    private String aggregateType;
    private long aggregateId;
    private String payload;

    public OrganizationOutboxEvent() {
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public long getTenantId() {
        return tenantId;
    }

    public void setTenantId(long tenantId) {
        this.tenantId = tenantId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public void setAggregateType(String aggregateType) {
        this.aggregateType = aggregateType;
    }

    public long getAggregateId() {
        return aggregateId;
    }

    public void setAggregateId(long aggregateId) {
        this.aggregateId = aggregateId;
    }
}

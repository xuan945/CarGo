package com.cargo.permission.dto;

import java.time.Instant;
import java.util.List;

/** 平台审计检索分页响应 DTO，不返回请求载荷或业务敏感字段。 */
public record AuditLogPageResponse(long total, int page, int pageSize, List<Item> items) {
    public record Item(long id, Long actorUserId, String sourceService, String action, String resourceType,
                       String resourceId, String requestId, String outcome, Instant occurredAt) { }
}

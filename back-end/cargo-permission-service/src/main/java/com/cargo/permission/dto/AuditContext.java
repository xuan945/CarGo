package com.cargo.permission.dto;

/**
 * 权限中心写操作的审计上下文 DTO
 *
 * 本 DTO 不对应数据库表，不携带用户名、令牌或其他敏感信息。
 *
 * - tenantId：操作所属租户。
 * - actorUserId：操作用户 ID。
 * - requestId：请求追踪标识。
 */
public record AuditContext(long tenantId, long actorUserId, String requestId) { }

package com.cargo.organization.client;

/**
 * 权限中心内部授权校验请求 DTO。
 *
 * 本 DTO 不对应组织数据库表，只传递权限决策所需的用户、租户、动作和资源上下文。
 *
 * - userId：当前操作用户 ID。
 * - tenantId：当前租户 ID。
 * - action：待执行权限动作。
 * - resourceType：资源类型。
 * - resourceOrganizationId：资源所属组织；租户级资源为 null。
 */
public record PermissionCheckRequest(
        long userId,
        long tenantId,
        String action,
        String resourceType,
        Long resourceOrganizationId
) { }

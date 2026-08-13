package com.cargo.permission.service;

import com.cargo.permission.dto.AuditContext;

/** 权限配置审计与策略变更 Outbox 的写入接口。 */
public interface PermissionAuditOperations {
    void recordSuccess(AuditContext context, String action, String resourceType, String resourceId);
    void recordFailure(AuditContext context, String action, String resourceType, String resourceId);
    void recordCatalogChanged(AuditContext context, long catalogVersion);
    void recordPolicyChanged(long tenantId, long roleId, long roleVersion);
}

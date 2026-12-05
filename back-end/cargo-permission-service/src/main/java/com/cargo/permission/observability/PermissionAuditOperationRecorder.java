package com.cargo.permission.observability;

import com.cargo.common.observability.AuditOperationRecorder;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.service.PermissionAuditOperations;
import com.cargo.permission.token.CurrentUser;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 权限服务接口访问审计记录器
 *
 * 使用 Web Filter 已建立的可信租户和操作者身份，再通过事务性 Outbox 发布统一
 * audit.created 事件。未认证请求不产生无法归属的伪审计记录。
 */
@Component
public class PermissionAuditOperationRecorder implements AuditOperationRecorder {
    private final PermissionAuditOperations auditOperations;

    /**
     * 创建权限服务接口访问审计记录器
     */
    public PermissionAuditOperationRecorder(
            PermissionAuditOperations auditOperations
    ) {
        this.auditOperations = auditOperations;
    }

    /**
     * 将已认证接口访问写入权限审计 Outbox
     */
    @Override
    public void record(
            String authorizationHeader,
            String requestId,
            String action,
            String resourceType,
            String resourceId,
            boolean success
    ) {
        CurrentUser user = JwtAuthenticationContext.principalOrNull(CurrentUser.class);
        if (user == null) {
            return;
        }

        AuditContext context = new AuditContext(
                user.tenantId(),
                user.userId(),
                resolveRequestId(requestId)
        );
        if (success) {
            auditOperations.recordSuccess(context, action, resourceType, resourceId);
        } else {
            auditOperations.recordFailure(context, action, resourceType, resourceId);
        }
    }

    /**
     * 读取或生成审计请求追踪 ID
     */
    private String resolveRequestId(String requestId) {
        return requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString()
                : requestId;
    }
}

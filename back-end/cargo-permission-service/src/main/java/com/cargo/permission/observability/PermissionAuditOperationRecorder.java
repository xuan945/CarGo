package com.cargo.permission.observability;

import com.cargo.common.observability.AuditOperationRecorder;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.service.PermissionAuditOperations;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 权限服务接口访问审计记录器
 *
 * 使用权限服务自己的 JWT 校验器建立可信租户和操作者身份，再通过事务性 Outbox
 * 发布统一 audit.created 事件。无效令牌不产生无法归属的伪审计记录。
 */
@Component
public class PermissionAuditOperationRecorder implements AuditOperationRecorder {
    private final AccessTokenVerifier tokenVerifier;
    private final PermissionAuditOperations auditOperations;

    /**
     * 创建权限服务接口访问审计记录器
     */
    public PermissionAuditOperationRecorder(
            AccessTokenVerifier tokenVerifier,
            PermissionAuditOperations auditOperations
    ) {
        this.tokenVerifier = tokenVerifier;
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
        CurrentUser user;
        try {
            user = tokenVerifier.verify(authorizationHeader);
        } catch (RuntimeException ignored) {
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

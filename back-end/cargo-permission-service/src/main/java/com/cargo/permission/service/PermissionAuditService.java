package com.cargo.permission.service;

import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.repository.PermissionOutboxRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限中心统一审计 Outbox 写入服务
 *
 * 调用方应在业务事务内写入成功审计，使业务状态与审计事件保持原子提交。
 */
@Service
public class PermissionAuditService implements PermissionAuditOperations {
    private final PermissionOutboxRepository outboxRepository;

    /** 创建权限中心审计服务并注入 Outbox 仓储。 */
    public PermissionAuditService(PermissionOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    /** 将成功操作写入待发布审计 Outbox。 */
    public void recordSuccess(
            AuditContext context,
            String action,
            String resourceType,
            String resourceId
    ) {
        if (context == null) {
            return;
        }
        outboxRepository.createAudit(
                UUID.randomUUID().toString(),
                context.tenantId(),
                context.actorUserId(),
                action,
                resourceType,
                resourceId,
                context.requestId(),
                "SUCCESS"
        );
    }

    /**
     * 在独立事务中记录被拒绝的管理请求
     * 业务事务回滚后仍保留拒绝证据
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(
            AuditContext context,
            String action,
            String resourceType,
            String resourceId
    ) {
        outboxRepository.createAudit(
                UUID.randomUUID().toString(),
                context.tenantId(),
                context.actorUserId(),
                action,
                resourceType,
                resourceId,
                context.requestId(),
                "FAILURE"
        );
    }

    /** 将目录版本变更写入待发布 Outbox。 */
    public void recordCatalogChanged(AuditContext context, long catalogVersion) {
        outboxRepository.createCatalogChanged(
                UUID.randomUUID().toString(),
                context.tenantId(),
                catalogVersion
        );
    }

    /** 将角色策略版本变更写入待发布 Outbox。 */
    public void recordPolicyChanged(long tenantId, long roleId, long roleVersion) {
        outboxRepository.createPolicyChanged(
                UUID.randomUUID().toString(),
                tenantId,
                roleId,
                roleVersion
        );
    }
}

package com.cargo.permission.service.impl;

import com.cargo.permission.dto.AuditLogPageResponse;
import com.cargo.permission.repository.PlatformAuditRepository;
import com.cargo.permission.service.AuditLogService;
import org.springframework.stereotype.Service;

/**
 * 平台审计日志查询业务实现
 *
 * 统一处理分页边界和动作过滤条件，Controller 不直接访问审计仓储。
 */
@Service
public class AuditLogServiceImpl implements AuditLogService {
    private final PlatformAuditRepository auditRepository;

    /**
     * 创建平台审计日志查询服务
     */
    public AuditLogServiceImpl(PlatformAuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    /**
     * 分页查询当前租户的审计日志
     */
    @Override
    public AuditLogPageResponse findPage(long tenantId, String action, int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedAction = action == null || action.isBlank() ? null : action.trim();
        int offset = (safePage - 1) * safePageSize;

        long total = auditRepository.count(tenantId, normalizedAction);
        return new AuditLogPageResponse(
                total,
                safePage,
                safePageSize,
                auditRepository.findPage(tenantId, normalizedAction, safePageSize, offset)
        );
    }
}

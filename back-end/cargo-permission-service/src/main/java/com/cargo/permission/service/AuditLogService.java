package com.cargo.permission.service;

import com.cargo.permission.dto.AuditLogPageResponse;

/**
 * 平台审计日志查询业务接口
 *
 * 负责规范化分页条件并将查询限制在当前激活租户内。
 */
public interface AuditLogService {

    AuditLogPageResponse findPage(long tenantId, String action, int page, int pageSize);
}

package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.observability.AuditOperation;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.permission.dto.AuditLogPageResponse;
import com.cargo.permission.service.AuditLogService;
import com.cargo.permission.token.CurrentUser;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台审计检索 HTTP 接口控制器
 *
 * 当前阶段只提供当前租户范围内的分页检索，不提供删除、修改或导出能力。
 */
@RestController
@RequestMapping("/api/v1/audits")
public class AuditLogController {
    private final AuditLogService auditLogService;

    /** 创建审计检索控制器。 */
    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /** 分页检索当前租户平台审计记录。 */
    @GetMapping
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "AUDIT_LOG_VIEWED", resourceType = "audit_log")
    public ApiResponse<AuditLogPageResponse> list(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        CurrentUser currentUser = RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        AuditLogPageResponse response = auditLogService.findPage(
                currentUser.tenantId(),
                action,
                page,
                pageSize
        );
        String resolvedRequestId = requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
        return ApiResponse.success(response, resolvedRequestId);
    }
}

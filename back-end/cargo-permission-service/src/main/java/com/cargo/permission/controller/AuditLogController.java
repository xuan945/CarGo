package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.permission.dto.AuditLogPageResponse;
import com.cargo.permission.repository.PlatformAuditRepository;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.token.AccessTokenVerifier;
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
    private final PlatformAuditRepository auditRepository;
    private final AccessTokenVerifier accessTokenVerifier;
    private final PermissionGuard permissionGuard;

    /** 创建审计检索控制器。 */
    public AuditLogController(
            PlatformAuditRepository auditRepository,
            AccessTokenVerifier accessTokenVerifier,
            PermissionGuard permissionGuard
    ) {
        this.auditRepository = auditRepository;
        this.accessTokenVerifier = accessTokenVerifier;
        this.permissionGuard = permissionGuard;
    }

    /** 分页检索当前租户平台审计记录。 */
    @GetMapping
    public ApiResponse<AuditLogPageResponse> list(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        int safePage = Math.max(page, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedAction = action == null || action.isBlank() ? null : action.trim();
        long total = auditRepository.count(currentUser.tenantId(), normalizedAction);
        AuditLogPageResponse response = new AuditLogPageResponse(
                total, safePage, safePageSize,
                auditRepository.findPage(currentUser.tenantId(), normalizedAction, safePageSize, (safePage - 1) * safePageSize)
        );
        String resolvedRequestId = requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
        return ApiResponse.success(response, resolvedRequestId);
    }
}

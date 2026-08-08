package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.permission.dto.PermissionMatrixResponse;
import com.cargo.permission.dto.PermissionPreviewRequest;
import com.cargo.permission.dto.PermissionPreviewResponse;
import com.cargo.permission.service.PermissionVisualizationService;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限矩阵与 RBAC 决策预览 HTTP 接口控制器
 *
 * 提供租户内的角色策略矩阵和授权预览。
 * 所有查询都从 access token 获得租户边界，不接受客户端传入 tenantId。
 */
@RestController
@RequestMapping("/api/v1")
public class PermissionVisualizationController {
    private final PermissionVisualizationService visualizationService;
    private final AccessTokenVerifier accessTokenVerifier;
    private final PermissionGuard permissionGuard;

    /** 创建权限可视化控制器。 */
    public PermissionVisualizationController(
            PermissionVisualizationService visualizationService,
            AccessTokenVerifier accessTokenVerifier,
            PermissionGuard permissionGuard
    ) {
        this.visualizationService = visualizationService;
        this.accessTokenVerifier = accessTokenVerifier;
        this.permissionGuard = permissionGuard;
    }

    /** 查询当前租户的角色权限矩阵。 */
    @GetMapping("/permissions/matrix")
    public ApiResponse<PermissionMatrixResponse> getMatrix(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        return ApiResponse.success(
                visualizationService.getMatrix(currentUser.tenantId()),
                resolveRequestId(requestId)
        );
    }

    /** 预览一个用户在当前租户内的授权决策。 */
    @PostMapping("/permissions/preview")
    public ApiResponse<PermissionPreviewResponse> preview(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody PermissionPreviewRequest request
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        return ApiResponse.success(
                visualizationService.preview(currentUser.tenantId(), request),
                resolveRequestId(requestId)
        );
    }

    /** 生成或复用请求追踪 ID。 */
    private String resolveRequestId(String requestId) {
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
    }
}

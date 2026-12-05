package com.cargo.vehicle.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.vehicle.dto.*;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.service.PreOwnedVehicleService;
import com.cargo.vehicle.token.CurrentUser;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;

import org.springframework.web.bind.annotation.*;

/**
 * 二手车 HTTP 接口控制器
 *
 * 公开列表只返回脱敏 DTO
 * Controller 只处理 JWT 和 RBAC 入口，车源行级范围与字段遮蔽由 Service 完成。
 */
@RestController
@RequestMapping("/api/v1/pre-owned-vehicles")
public class PreOwnedVehicleController {
    private final PreOwnedVehicleService vehicleService;

    /**
     * 创建二手车控制器
     */
    public PreOwnedVehicleController(PreOwnedVehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    /**
     * 分页查询门户已发布二手车
     */
    @GetMapping
    @RbacRequirePermission(value = "pre_owned_vehicle:read", requestParameter = "organizationId")
    public ApiResponse<?> list(
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long organizationId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            HttpServletRequest request
    ) {
        if (organizationId != null) {
            CurrentUser user = currentUser();
            String resolvedRequestId = requestId(requestId);
            return ApiResponse.success(vehicleService.listManaged(
                    user, organizationId, status, page, pageSize, resolvedRequestId,
                    request.getRemoteAddr(), request.getHeader("User-Agent")), resolvedRequestId);
        }
        return ApiResponse.success(vehicleService.listPublished(brand, page, pageSize), requestId(requestId));
    }

    /**
     * 创建二手车草稿
     */
    @PostMapping
    @RbacRequirePermission("pre_owned_vehicle:create")
    public ApiResponse<PreOwnedVehicle> create(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreatePreOwnedVehicleRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.createManaged(user, request, resolvedRequestId), resolvedRequestId);
    }

    /**
     * 更新二手车草稿
     */
    @PatchMapping("/{id}")
    @RbacRequirePermission("pre_owned_vehicle:update")
    public ApiResponse<PreOwnedVehicle> update(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody UpdatePreOwnedVehicleRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.updateManaged(user, id, request, resolvedRequestId), resolvedRequestId);
    }

    /**
     * 查询当前租户二手车详情
     */
    @GetMapping("/{id}")
    @RbacRequirePermission(value = "pre_owned_vehicle:read", optional = true)
    public ApiResponse<?> get(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            HttpServletRequest request
    ) {
        if (authorization == null || authorization.isBlank()) {
            return ApiResponse.success(vehicleService.getPublished(id), requestId(requestId));
        }
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.detailManaged(
                user, id, resolvedRequestId, request.getRemoteAddr(), request.getHeader("User-Agent")),
                resolvedRequestId);
    }


    /**
     * 覆盖当前内嵌检测报告
     */
    @PutMapping("/{id}/inspection-report")
    @RbacRequirePermission("pre_owned_vehicle:update")
    public ApiResponse<PreOwnedVehicle> replaceReport(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody UpdateInspectionReportRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.replaceReportManaged(user, id, resolvedRequestId, request), resolvedRequestId);
    }

    /**
     * 发布二手车
     */
    @PostMapping("/{id}/publish")
    @RbacRequirePermission("pre_owned_vehicle:publish")
    public ApiResponse<PreOwnedVehicle> publish(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody VersionRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.publishManaged(user, id, request.version(), resolvedRequestId), resolvedRequestId);
    }

    /**
     * 将已发布二手车下架并退回草稿
     */
    @PostMapping("/{id}/unpublish")
    @RbacRequirePermission("pre_owned_vehicle:unpublish")
    public ApiResponse<PreOwnedVehicle> unpublish(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody VersionRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.unpublishManaged(user, id, request.version(), resolvedRequestId), resolvedRequestId);
    }

    /**
     * 删除未发布二手车草稿。
     */
    @DeleteMapping("/{id}")
    @RbacRequirePermission("pre_owned_vehicle:delete")
    public ApiResponse<Void> deleteDraft(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody VersionRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        vehicleService.deleteDraftManaged(user, id, request.version(), resolvedRequestId);
        return ApiResponse.success(null, resolvedRequestId);
    }

    /**
     * 生成或复用请求追踪 ID
     */
    private String requestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }

    /**
     * 读取 RBAC 切面已校验的二手车后台用户
     */
    private CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
    }
}

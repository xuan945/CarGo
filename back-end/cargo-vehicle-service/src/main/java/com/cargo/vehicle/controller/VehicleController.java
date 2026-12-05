package com.cargo.vehicle.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.vehicle.dto.CreateVehicleRequest;
import com.cargo.vehicle.dto.PublicVehicleResponse;
import com.cargo.vehicle.dto.UpdateVehicleRequest;
import com.cargo.vehicle.dto.VersionRequest;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.service.VehicleService;
import com.cargo.vehicle.token.CurrentUser;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 新车 HTTP 接口控制器
 *
 * 公开接口仅返回已发布安全 DTO
 * Controller 只保留 JWT 身份边界和 RBAC 注解，ABAC 交由 VehicleService 处理。
 */
@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {
    private final VehicleService vehicleService;

    /**
     * 创建新车 HTTP 控制器
     */
    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    /**
     * 分页查询门户已发布新车或后台 ABAC 范围内的新车
     */
    @GetMapping
    @RbacRequirePermission(value = "vehicle:read", requestParameter = "organizationId")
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
                    user, organizationId, brand, status, page, pageSize, resolvedRequestId,
                    request.getRemoteAddr(), request.getHeader("User-Agent")), resolvedRequestId);
        }
        return ApiResponse.success(vehicleService.listPublished(brand, page, pageSize), requestId(requestId));
    }

    /**
     * 创建当前用户 ABAC 组织范围内的新车草稿
     */
    @PostMapping
    @RbacRequirePermission("vehicle:create")
    public ApiResponse<Vehicle> create(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateVehicleRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.createManaged(user, request, resolvedRequestId), resolvedRequestId);
    }

    /**
     * 更新当前用户 ABAC 范围内的新车草稿
     */
    @PatchMapping("/{id}")
    @RbacRequirePermission("vehicle:update")
    public ApiResponse<Vehicle> update(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long id,
            @Valid @RequestBody UpdateVehicleRequest request
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.updateManaged(user, id, request, resolvedRequestId), resolvedRequestId);
    }

    /**
     * 匿名查询已发布详情，或按后台 RBAC 与 ABAC 查询管理详情
     */
    @GetMapping("/{id}")
    @RbacRequirePermission(value = "vehicle:read", optional = true)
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
     * 发布新车草稿
     */
    @PostMapping("/{id}/publish")
    @RbacRequirePermission("vehicle:publish")
    public ApiResponse<Vehicle> publish(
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
     * 下架已发布新车并退回草稿状态
     */
    @PostMapping("/{id}/unpublish")
    @RbacRequirePermission("vehicle:unpublish")
    public ApiResponse<Vehicle> unpublish(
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
     * 删除未发布的新车草稿
     */
    @DeleteMapping("/{id}")
    @RbacRequirePermission("vehicle:delete")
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
     * 优先复用调用方请求 ID，缺失时生成新的追踪 ID
     */
    private String requestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }

    /**
     * 读取 RBAC 切面已校验的新车后台用户
     */
    private CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
    }
}

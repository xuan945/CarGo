package com.cargo.vehicle.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.vehicle.dto.*;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.service.PreOwnedVehicleService;
import com.cargo.vehicle.service.AbacResponseMapper;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.token.AccessTokenVerifier;
import com.cargo.vehicle.token.CurrentUser;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;

import org.springframework.web.bind.annotation.*;

/**
 * 二手车 HTTP 接口控制器
 * <p>
 * 公开列表只返回脱敏 DTO
 * 写操作以 JWT 租户、车源所属组织和权限中心决策为边界
 */
@RestController
@RequestMapping("/api/v1/pre-owned-vehicles")
public class PreOwnedVehicleController {
    private final PreOwnedVehicleService vehicleService;
    private final AccessTokenVerifier accessTokenVerifier;
    private final VehicleAccessService vehicleAccessService;

    /**
     * 创建二手车控制器
     */
    public PreOwnedVehicleController(PreOwnedVehicleService vehicleService, AccessTokenVerifier accessTokenVerifier, VehicleAccessService vehicleAccessService) {
        this.vehicleService = vehicleService;
        this.accessTokenVerifier = accessTokenVerifier;
        this.vehicleAccessService = vehicleAccessService;
    }

    /**
     * 分页查询门户已发布二手车
     */
    @GetMapping
    public ApiResponse<?> list(@RequestParam(required = false) String brand, @RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize, @RequestParam(required = false) Long organizationId, @RequestHeader(value = "Authorization", required = false) String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, HttpServletRequest request) {
        if (organizationId != null) {
            CurrentUser user = accessTokenVerifier.verify(authorization);
            String resolvedRequestId = requestId(requestId);
            AbacDataScope scope = vehicleAccessService.requireScope(user, "pre_owned_vehicle:read", "pre_owned_vehicle", organizationId, resolvedRequestId, request.getRemoteAddr(), request.getHeader("User-Agent"));
            var result = vehicleService.listByOrganizations(
                    user.tenantId(), scope.organizationIds(),
                    status, page, pageSize);
            return ApiResponse.success(new VehiclePageResponse<>(result.items().stream().map(item -> AbacResponseMapper.preOwned(item, scope)).toList(), result.total(), result.page(), result.pageSize()), resolvedRequestId);
        }
        return ApiResponse.success(vehicleService.listPublished(brand, page, pageSize), requestId(requestId));
    }

    /**
     * 创建二手车草稿
     */
    @PostMapping
    public ApiResponse<PreOwnedVehicle> create(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @Valid @RequestBody CreatePreOwnedVehicleRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        vehicleAccessService.requireTarget(user, "pre_owned_vehicle:create", "pre_owned_vehicle", request.organizationId(), requestId(requestId));
        return ApiResponse.success(vehicleService.create(user.tenantId(), request), requestId(requestId));
    }

    /**
     * 更新二手车草稿
     */
    @PatchMapping("/{id}")
    public ApiResponse<PreOwnedVehicle> update(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody UpdatePreOwnedVehicleRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        PreOwnedVehicle vehicle = requireAuthorizedVehicle(user, id, "pre_owned_vehicle:update");
        return ApiResponse.success(vehicleService.update(user.tenantId(), vehicle.getId(), request), requestId(requestId));
    }

    /**
     * 查询当前租户二手车详情
     */
    @GetMapping("/{id}")
    public ApiResponse<?> get(@RequestHeader(value = "Authorization", required = false) String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, HttpServletRequest request) {
        if (authorization == null || authorization.isBlank()) {
            return ApiResponse.success(vehicleService.getPublished(id), requestId(requestId));
        }
        CurrentUser user = accessTokenVerifier.verify(authorization);
        PreOwnedVehicle vehicle = vehicleService.get(user.tenantId(), id);
        AbacDataScope scope = vehicleAccessService.requireScope(user, "pre_owned_vehicle:read", "pre_owned_vehicle", vehicle.getOrganizationId(), requestId(requestId), request.getRemoteAddr(), request.getHeader("User-Agent"));
        var detail = vehicleService.managementDetail(user.tenantId(), id);
        return ApiResponse.success(AbacResponseMapper.addMasked(
                AbacResponseMapper.preOwned(vehicle, scope),
                "acquisitionCost",
                detail.acquisitionCost(),
                scope
        ), requestId(requestId));
    }


    /**
     * 覆盖当前内嵌检测报告
     */
    @PutMapping("/{id}/inspection-report")
    public ApiResponse<PreOwnedVehicle> replaceReport(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody UpdateInspectionReportRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        requireAuthorizedVehicle(user, id, "pre_owned_vehicle:update");
        String resolvedRequestId = requestId(requestId);
        return ApiResponse.success(vehicleService.replaceReport(user.tenantId(), user.userId(), id, resolvedRequestId, request), resolvedRequestId);
    }

    /**
     * 发布二手车
     */
    @PostMapping("/{id}/publish")
    public ApiResponse<PreOwnedVehicle> publish(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        requireAuthorizedVehicle(user, id, "pre_owned_vehicle:publish");
        return ApiResponse.success(vehicleService.publish(user.tenantId(), id, request.version()), requestId(requestId));
    }

    /**
     * 将已发布二手车下架并退回草稿
     */
    @PostMapping("/{id}/unpublish")
    public ApiResponse<PreOwnedVehicle> unpublish(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        requireAuthorizedVehicle(user, id, "pre_owned_vehicle:unpublish");
        return ApiResponse.success(vehicleService.unpublish(user.tenantId(), id, request.version()), requestId(requestId));
    }

    /**
     * 删除未发布二手车草稿。
     */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteDraft(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        requireAuthorizedVehicle(user, id, "pre_owned_vehicle:delete");
        vehicleService.deleteDraft(user.tenantId(), id, request.version());
        return ApiResponse.success(null, requestId(requestId));
    }

    /**
     * 读取车源并执行组织范围授权
     */
    private PreOwnedVehicle requireAuthorizedVehicle(CurrentUser user, long id, String action) {
        PreOwnedVehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, action, "pre_owned_vehicle", vehicle.getOrganizationId(), null);
        return vehicle;
    }

    /**
     * 生成或复用请求追踪 ID
     */
    private String requestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }
}

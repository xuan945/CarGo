package com.cargo.vehicle.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.vehicle.dto.CreateVehicleRequest;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.dto.PublicVehicleResponse;
import com.cargo.vehicle.dto.UpdateVehicleRequest;
import com.cargo.vehicle.dto.VehiclePageResponse;
import com.cargo.vehicle.dto.VersionRequest;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.service.VehicleService;
import com.cargo.vehicle.service.AbacResponseMapper;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.token.AccessTokenVerifier;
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
 * 所有写操作均校验 JWT、租户资源归属和权限中心策略
 */
@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {
    private final VehicleService vehicleService;
    private final AccessTokenVerifier accessTokenVerifier;
    private final VehicleAccessService vehicleAccessService;

    /** 创建新车控制器 */
    public VehicleController(VehicleService vehicleService, AccessTokenVerifier accessTokenVerifier, VehicleAccessService vehicleAccessService) {
        this.vehicleService = vehicleService;
        this.accessTokenVerifier = accessTokenVerifier;
        this.vehicleAccessService = vehicleAccessService;
    }

    /** 分页查询门户已发布新车 */
    @GetMapping
    public ApiResponse<?> list(@RequestParam(required = false) String brand, @RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize, @RequestParam(required = false) Long organizationId, @RequestHeader(value = "Authorization", required = false) String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, HttpServletRequest request) {
        if (organizationId != null) {
            CurrentUser user = accessTokenVerifier.verify(authorization);
            String resolvedRequestId = requestId(requestId);
            AbacDataScope scope = vehicleAccessService.requireScope(
                    user,
                    "vehicle:read",
                    "vehicle",
                    organizationId,
                    resolvedRequestId, request.getRemoteAddr(), request.getHeader("User-Agent")
            );
            var vehiclePage = vehicleService.listByOrganizations(
                            user.tenantId(),
                            scope.organizationIds(),
                            brand,
                            status,
                            page,
                            pageSize
                    );
            return ApiResponse.success(new VehiclePageResponse<>(vehiclePage.items().stream().map(item -> AbacResponseMapper.vehicle(item, scope)).toList(), vehiclePage.total(), vehiclePage.page(), vehiclePage.pageSize()), resolvedRequestId);
        }
        return ApiResponse.success(vehicleService.listPublished(brand, page, pageSize), requestId(requestId));
    }

    /** 创建新车草稿 */
    @PostMapping
    public ApiResponse<Vehicle> create(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @Valid @RequestBody CreateVehicleRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        vehicleAccessService.requireTarget(
                user,
                "vehicle:create",
                "vehicle",
                request.organizationId(),
                requestId(requestId)
        );
        return ApiResponse.success(vehicleService.create(user.tenantId(), request), requestId(requestId));
    }

    /** 更新新车草稿 */
    @PatchMapping("/{id}")
    public ApiResponse<Vehicle> update(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody UpdateVehicleRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        Vehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle:update", "vehicle", vehicle.getOrganizationId(), requestId(requestId));
        return ApiResponse.success(vehicleService.update(user.tenantId(), id, request), requestId(requestId));
    }

    /** 查询当前租户新车详情 */
    @GetMapping("/{id}")
    public ApiResponse<?> get(@RequestHeader(value = "Authorization", required = false) String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, HttpServletRequest request) {
        if (authorization == null || authorization.isBlank()) {
            return ApiResponse.success(vehicleService.getPublished(id), requestId(requestId));
        }
        CurrentUser user = accessTokenVerifier.verify(authorization);
        Vehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle:read", "vehicle", vehicle.getOrganizationId(), requestId(requestId));
        AbacDataScope scope = vehicleAccessService.requireScope(user, "vehicle:read", "vehicle", vehicle.getOrganizationId(), requestId(requestId), request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ApiResponse.success(AbacResponseMapper.vehicle(vehicle, scope), requestId(requestId));
    }

    /** 发布新车 */
    @PostMapping("/{id}/publish")
    public ApiResponse<Vehicle> publish(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        Vehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle:publish", "vehicle", vehicle.getOrganizationId(), requestId(requestId));
        return ApiResponse.success(vehicleService.publish(user.tenantId(), id, request.version()), requestId(requestId));
    }

    /** 下架已发布新车。 */
    @PostMapping("/{id}/unpublish")
    public ApiResponse<Vehicle> unpublish(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        Vehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle:unpublish", "vehicle", vehicle.getOrganizationId(), requestId(requestId));
        return ApiResponse.success(vehicleService.unpublish(user.tenantId(), id, request.version()), requestId(requestId));
    }

    /** 删除未发布的新车草稿。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteDraft(@RequestHeader("Authorization") String authorization, @RequestHeader(value = "X-Request-Id", required = false) String requestId, @PathVariable long id, @Valid @RequestBody VersionRequest request) {
        CurrentUser user = accessTokenVerifier.verify(authorization);
        Vehicle vehicle = vehicleService.get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle:delete", "vehicle", vehicle.getOrganizationId(), requestId(requestId));
        vehicleService.deleteDraft(user.tenantId(), id, request.version());
        return ApiResponse.success(null, requestId(requestId));
    }

    /** 生成或复用请求追踪 ID */
    private String requestId(String value) { return value == null || value.isBlank() ? UUID.randomUUID().toString() : value; }
}

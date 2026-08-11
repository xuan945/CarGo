package com.cargo.vehicle.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.config.InternalServiceProperties;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.repository.PreOwnedVehicleRepository;
import com.cargo.vehicle.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 受信车辆归属查询接口
 *
 * 仅返回已发布车辆的主键、租户和门店归属，
 * 不暴露 VIN、成本或检测报告。
 */
@RestController
@RequestMapping("/internal")
public class InternalVehicleController {
    private final VehicleRepository vehicleRepository;
    private final PreOwnedVehicleRepository preOwnedVehicleRepository;
    private final InternalServiceProperties properties;

    /** 创建受信车辆查询控制器。 */
    public InternalVehicleController(
            VehicleRepository vehicleRepository,
            PreOwnedVehicleRepository preOwnedVehicleRepository,
            InternalServiceProperties properties
    ) {
        this.vehicleRepository = vehicleRepository;
        this.preOwnedVehicleRepository = preOwnedVehicleRepository;
        this.properties = properties;
    }

    /** 返回已发布新车的租户和门店归属。 */
    @GetMapping("/vehicles/{id}/lead-scope")
    public VehicleScope vehicleScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        Vehicle vehicle = vehicleRepository.findPublishedById(id)
                .orElseThrow(() -> new BusinessException(
                        "PUBLISHED_VEHICLE_NOT_FOUND",
                        "已发布新车不存在",
                        HttpStatus.NOT_FOUND
                ));
        return new VehicleScope(vehicle.getId(), vehicle.getTenantId(), vehicle.getOrganizationId());
    }

    /** 返回已发布二手车的线索归属，并保持与新车线索接口一致。 */
    @GetMapping("/pre-owned-vehicles/{id}/lead-scope")
    public VehicleScope preOwnedLeadScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        PreOwnedVehicle vehicle = preOwnedVehicleRepository.findPublishedById(id)
                .orElseThrow(() -> new BusinessException(
                        "PUBLISHED_PRE_OWNED_VEHICLE_NOT_FOUND",
                        "已发布二手车车源不存在",
                        HttpStatus.NOT_FOUND
                ));
        return new VehicleScope(vehicle.getId(), vehicle.getTenantId(), vehicle.getOrganizationId());
    }

    /** 返回已发布二手车车源的租户和卖方门店归属。 */
    @GetMapping("/pre-owned-vehicles/{id}/auction-scope")
    public PreOwnedScope preOwnedScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        PreOwnedVehicle vehicle = preOwnedVehicleRepository.findPublishedById(id)
                .orElseThrow(() -> new BusinessException(
                        "PUBLISHED_PRE_OWNED_VEHICLE_NOT_FOUND",
                        "已发布二手车车源不存在",
                        HttpStatus.NOT_FOUND
                ));
        return new PreOwnedScope(vehicle.getId(), vehicle.getTenantId(), vehicle.getOrganizationId());
    }

    /** 受信拍卖服务同步二手车在拍卖期间的展示状态。 */
    @PostMapping("/pre-owned-vehicles/{id}/auction-status")
    public void changePreOwnedAuctionStatus(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id,
            @RequestParam long tenantId,
            @RequestParam String status
    ) {
        verifyToken(token);
        int changed = "AUCTIONING".equals(status)
                ? preOwnedVehicleRepository.markAuctioning(id, tenantId)
                : "PUBLISHED".equals(status)
                ? preOwnedVehicleRepository.restorePublishedAfterAuction(id, tenantId)
                : 0;
        if (changed != 1) {
            throw new BusinessException(
                    "PRE_OWNED_AUCTION_STATUS_CONFLICT",
                    "二手车当前状态不允许切换拍卖状态",
                    HttpStatus.CONFLICT
            );
        }
    }

    /** 校验受信服务令牌。 */
    private void verifyToken(String token) {
        boolean valid = properties.token() != null
                && !properties.token().isBlank()
                && properties.token().equals(token);
        if (!valid) {
            throw new BusinessException(
                    "INTERNAL_ACCESS_DENIED",
                    "内部服务身份校验失败",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    public record VehicleScope(long vehicleId, long tenantId, long organizationId) { }

    public record PreOwnedScope(long preOwnedVehicleId, long tenantId, long organizationId) { }
}

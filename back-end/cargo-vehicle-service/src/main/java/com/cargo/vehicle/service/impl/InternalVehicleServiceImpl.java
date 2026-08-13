package com.cargo.vehicle.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.dto.InternalPreOwnedScopeResponse;
import com.cargo.vehicle.dto.InternalVehicleScopeResponse;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.repository.PreOwnedVehicleRepository;
import com.cargo.vehicle.repository.VehicleRepository;
import com.cargo.vehicle.service.InternalVehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 车辆受信内部业务实现
 *
 * 只读取已发布车源的业务归属，并维护二手车参与拍卖期间的状态。
 * 本类不处理内部服务令牌，服务身份认证由 Controller 边界完成。
 */
@Service
public class InternalVehicleServiceImpl implements InternalVehicleService {
    private final VehicleRepository vehicleRepository;
    private final PreOwnedVehicleRepository preOwnedVehicleRepository;

    /**
     * 创建车辆受信内部业务服务
     */
    public InternalVehicleServiceImpl(
            VehicleRepository vehicleRepository,
            PreOwnedVehicleRepository preOwnedVehicleRepository
    ) {
        this.vehicleRepository = vehicleRepository;
        this.preOwnedVehicleRepository = preOwnedVehicleRepository;
    }

    /**
     * 查询已发布新车的业务归属
     */
    @Override
    public InternalVehicleScopeResponse getPublishedVehicleScope(long vehicleId) {
        Vehicle vehicle = vehicleRepository.findPublishedById(vehicleId)
                .orElseThrow(() -> new BusinessException(
                        "PUBLISHED_VEHICLE_NOT_FOUND",
                        "已发布新车不存在",
                        HttpStatus.NOT_FOUND
                ));
        return new InternalVehicleScopeResponse(
                vehicle.getId(),
                vehicle.getTenantId(),
                vehicle.getOrganizationId()
        );
    }

    /**
     * 查询已发布二手车的业务归属
     */
    @Override
    public InternalVehicleScopeResponse getPublishedPreOwnedVehicleScope(long vehicleId) {
        PreOwnedVehicle vehicle = requirePublishedPreOwnedVehicle(vehicleId);
        return new InternalVehicleScopeResponse(
                vehicle.getId(),
                vehicle.getTenantId(),
                vehicle.getOrganizationId()
        );
    }

    /**
     * 查询已发布二手车的拍卖归属
     */
    @Override
    public InternalPreOwnedScopeResponse getPublishedPreOwnedAuctionScope(long vehicleId) {
        PreOwnedVehicle vehicle = requirePublishedPreOwnedVehicle(vehicleId);
        return new InternalPreOwnedScopeResponse(
                vehicle.getId(),
                vehicle.getTenantId(),
                vehicle.getOrganizationId()
        );
    }

    /**
     * 同步二手车参与拍卖期间的展示状态
     */
    @Override
    public void changePreOwnedAuctionStatus(long vehicleId, long tenantId, String status) {
        int changed = switch (status) {
            case "AUCTIONING" -> preOwnedVehicleRepository.markAuctioning(vehicleId, tenantId);
            case "PUBLISHED" -> preOwnedVehicleRepository.restorePublishedAfterAuction(vehicleId, tenantId);
            default -> 0;
        };
        if (changed != 1) {
            throw new BusinessException(
                    "PRE_OWNED_AUCTION_STATUS_CONFLICT",
                    "二手车当前状态不允许切换拍卖状态",
                    HttpStatus.CONFLICT
            );
        }
    }

    /**
     * 读取已发布二手车并统一处理不存在状态
     */
    private PreOwnedVehicle requirePublishedPreOwnedVehicle(long vehicleId) {
        return preOwnedVehicleRepository.findPublishedById(vehicleId)
                .orElseThrow(() -> new BusinessException(
                        "PUBLISHED_PRE_OWNED_VEHICLE_NOT_FOUND",
                        "已发布二手车车源不存在",
                        HttpStatus.NOT_FOUND
                ));
    }
}

package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.InternalPreOwnedScopeResponse;
import com.cargo.vehicle.dto.InternalVehicleScopeResponse;

/**
 * 车辆受信内部业务接口
 *
 * 提供已发布车源归属查询和拍卖状态同步能力。
 */
public interface InternalVehicleService {

    InternalVehicleScopeResponse getPublishedVehicleScope(long vehicleId);

    InternalVehicleScopeResponse getPublishedPreOwnedVehicleScope(long vehicleId);

    InternalPreOwnedScopeResponse getPublishedPreOwnedAuctionScope(long vehicleId);

    void changePreOwnedAuctionStatus(long vehicleId, long tenantId, String status);
}

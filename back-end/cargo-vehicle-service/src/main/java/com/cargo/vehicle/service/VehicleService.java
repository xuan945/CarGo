package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.CreateVehicleRequest;
import com.cargo.vehicle.dto.UpdateVehicleRequest;
import com.cargo.vehicle.dto.VehiclePageResponse;
import com.cargo.vehicle.dto.PublicVehicleResponse;
import com.cargo.vehicle.entity.Vehicle;

import java.util.List;

/**
 * 新车领域服务接口
 */
public interface VehicleService {
    Vehicle create(long tenantId, CreateVehicleRequest request);

    Vehicle get(long tenantId, long id);

    PublicVehicleResponse getPublished(long id);

    Vehicle update(long tenantId, long id, UpdateVehicleRequest request);

    Vehicle publish(long tenantId, long id, long version);

    Vehicle unpublish(long tenantId, long id, long version);

    void deleteDraft(long tenantId, long id, long version);

    VehiclePageResponse<PublicVehicleResponse> listPublished(String brand, int page, int pageSize);

    VehiclePageResponse<Vehicle> listByOrganizations(long tenantId, List<Long> organizationIds, String brand, String status, int page, int pageSize);
}

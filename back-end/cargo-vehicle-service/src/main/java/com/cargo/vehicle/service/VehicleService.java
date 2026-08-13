package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.CreateVehicleRequest;
import com.cargo.vehicle.dto.UpdateVehicleRequest;
import com.cargo.vehicle.dto.VehiclePageResponse;
import com.cargo.vehicle.dto.PublicVehicleResponse;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.token.CurrentUser;

import java.util.List;
import java.util.Map;

/**
 * 新车领域服务接口
 */
public interface VehicleService {
    VehiclePageResponse<Map<String, Object>> listManaged(CurrentUser user, Long organizationId, String brand,
                                                          String status, int page, int pageSize,
                                                          String requestId, String clientIp, String userAgent);

    Map<String, Object> detailManaged(CurrentUser user, long id, String requestId, String clientIp, String userAgent);

    Vehicle createManaged(CurrentUser user, CreateVehicleRequest request, String requestId);

    Vehicle updateManaged(CurrentUser user, long id, UpdateVehicleRequest request, String requestId);

    Vehicle publishManaged(CurrentUser user, long id, long version, String requestId);

    Vehicle unpublishManaged(CurrentUser user, long id, long version, String requestId);

    void deleteDraftManaged(CurrentUser user, long id, long version, String requestId);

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

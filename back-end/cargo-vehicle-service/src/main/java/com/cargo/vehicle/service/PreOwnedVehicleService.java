package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.*;
import com.cargo.vehicle.entity.PreOwnedVehicle;

import java.util.List;

/**
 * 二手车车源业务接口，处理草稿与内嵌检测报告覆盖
 */
public interface PreOwnedVehicleService {
    PreOwnedVehicle create(long tenantId, CreatePreOwnedVehicleRequest request);

    PreOwnedVehicle get(long tenantId, long id);
    PreOwnedVehicleDetailResponse managementDetail(long tenantId, long id);

    PublicPreOwnedVehicleResponse getPublished(long id);

    PreOwnedVehicle update(long tenantId, long id, UpdatePreOwnedVehicleRequest request);

    PreOwnedVehicle replaceReport(long tenantId, long actorUserId, long id, String requestId, UpdateInspectionReportRequest request);

    PreOwnedVehicle publish(long tenantId, long id, long version);

    PreOwnedVehicle unpublish(long tenantId, long id, long version);

    void deleteDraft(long tenantId, long id, long version);

    VehiclePageResponse<PublicPreOwnedVehicleResponse> listPublished(String brand, int page, int pageSize);

    VehiclePageResponse<PreOwnedVehicle> listByOrganizations(long tenantId, List<Long> organizationIds, String status, int page, int pageSize);
}
